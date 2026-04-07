#!/usr/bin/env python3
"""
FeatureAgent — turns a natural-language feature prompt into structured GitHub Issues.

Flow:
  You write a prompt  →  FeatureAgent analyses the code  →  creates Issue(s)
  with label "ready-for-tests"  →  TestAgent picks them up  →  CodeAgent implements.

Usage:
  python agents/feature_agent.py "Add draw by threefold repetition"
  python agents/feature_agent.py  # interactive prompt
  ANTHROPIC_API_KEY=sk-... python agents/feature_agent.py "PGN export"
"""

from __future__ import annotations

import json
import sys
from typing import Any

import anthropic
from tools import (
    add_github_issue_comment,
    add_github_issue_label,
    create_github_issue,
    create_github_label,
    list_files,
    list_github_issues,
    read_file,
    read_github_issue,
)

MODEL = "claude-opus-4-6"

# Labels used across the pipeline
LABEL_READY    = "ready-for-tests"
LABEL_TESTING  = "tests-written"
LABEL_DONE     = "agent-done"
LABEL_FEATURE  = "agent-feature"

SYSTEM_PROMPT = f"""You are a software architect and product manager for a Scala chess game.
Your job is to turn a feature request into one or more well-structured GitHub Issues
that the TestAgent and CodeAgent can act on automatically.

═══════════════════════════════════════════════════════════
  WHAT YOU MAY DO:
  ✅ Read any project file (read_file, list_files)
  ✅ Read existing GitHub Issues (list_github_issues, read_github_issue)
  ✅ Create GitHub Issues (create_github_issue)
  ✅ Add labels and comments (add_github_issue_label, add_github_issue_comment)
  ❌ NEVER write source or test files — that is not your job
═══════════════════════════════════════════════════════════

YOUR WORKFLOW:
1. list_files("src/main/scala") — understand existing code structure
2. Read relevant source files to understand where the feature fits
3. list_github_issues() — avoid creating duplicate issues
4. Break the feature into the smallest meaningful units (1 issue per unit)
5. For each issue call create_github_issue() with the structured body below
6. Call add_github_issue_label(number, "{LABEL_READY}") on every new issue
7. Post a summary comment linking all created issues

ISSUE BODY FORMAT — use this EXACTLY so downstream agents can parse it:
```
## Feature Description
<1-2 sentences what this does and why>

## Acceptance Criteria
- [ ] <testable criterion 1>
- [ ] <testable criterion 2>
- [ ] <...>

## Affected Files
- `src/main/scala/chess/...` — <why>

## New / Changed Public API
```scala
// new or modified signatures
```

## Out of Scope
- <what this issue explicitly does NOT include>

## Notes for TestAgent
<hints about edge cases, tricky logic, what scenarios to cover>

## Notes for CodeAgent
<hints about implementation approach, which design patterns to follow>
```

ISSUE SPLITTING RULES:
- One issue per logical unit (model change, controller change, parser change, etc.)
- If issue B depends on issue A: mention it in issue B's body ("Depends on #N")
- Keep each issue implementable in one coding session
- Prefer more smaller issues over one giant one

LABEL GUIDELINES:
- Always add "{LABEL_READY}" after creating an issue (triggers TestAgent)
- Always add "{LABEL_FEATURE}" so humans know it was AI-generated
- Add "enhancement" for new features, "bug" for fixes

After creating all issues, respond with a brief summary table."""

# ---------------------------------------------------------------------------
# Tool definitions
# ---------------------------------------------------------------------------

TOOLS: list[dict] = [
    {
        "name": "list_files",
        "description": "List all files in a directory recursively.",
        "input_schema": {
            "type": "object",
            "properties": {"directory": {"type": "string"}},
            "required": ["directory"],
        },
    },
    {
        "name": "read_file",
        "description": "Read any project file.",
        "input_schema": {
            "type": "object",
            "properties": {"path": {"type": "string"}},
            "required": ["path"],
        },
    },
    {
        "name": "list_github_issues",
        "description": "List open GitHub issues, optionally filtered by label.",
        "input_schema": {
            "type": "object",
            "properties": {
                "label": {"type": "string", "description": "Filter by label (optional)"},
                "state":  {"type": "string", "enum": ["open", "closed", "all"], "default": "open"},
            },
        },
    },
    {
        "name": "read_github_issue",
        "description": "Read a single GitHub issue by number.",
        "input_schema": {
            "type": "object",
            "properties": {"number": {"type": "integer"}},
            "required": ["number"],
        },
    },
    {
        "name": "create_github_issue",
        "description": "Create a new GitHub issue. Returns {url, number}.",
        "input_schema": {
            "type": "object",
            "properties": {
                "title":  {"type": "string"},
                "body":   {"type": "string", "description": "Markdown body using the required format"},
                "labels": {
                    "type": "array",
                    "items": {"type": "string"},
                    "description": f"Always include '{LABEL_FEATURE}' and '{LABEL_READY}'",
                },
            },
            "required": ["title", "body", "labels"],
        },
    },
    {
        "name": "add_github_issue_label",
        "description": "Add a label to an existing issue.",
        "input_schema": {
            "type": "object",
            "properties": {
                "number": {"type": "integer"},
                "label":  {"type": "string"},
            },
            "required": ["number", "label"],
        },
    },
    {
        "name": "add_github_issue_comment",
        "description": "Post a comment on a GitHub issue.",
        "input_schema": {
            "type": "object",
            "properties": {
                "number": {"type": "integer"},
                "body":   {"type": "string"},
            },
            "required": ["number", "body"],
        },
    },
]


# ---------------------------------------------------------------------------
# Tool dispatcher
# ---------------------------------------------------------------------------

def dispatch(name: str, inputs: dict[str, Any]) -> str:
    match name:
        case "list_files":
            return list_files(inputs["directory"])
        case "read_file":
            return read_file(inputs["path"])
        case "list_github_issues":
            return list_github_issues(
                label=inputs.get("label", ""),
                state=inputs.get("state", "open"),
            )
        case "read_github_issue":
            return read_github_issue(inputs["number"])
        case "create_github_issue":
            return create_github_issue(inputs["title"], inputs["body"], inputs["labels"])
        case "add_github_issue_label":
            return add_github_issue_label(inputs["number"], inputs["label"])
        case "add_github_issue_comment":
            return add_github_issue_comment(inputs["number"], inputs["body"])
        case _:
            return f"ERROR: Unknown tool: {name}"


# ---------------------------------------------------------------------------
# Label bootstrap — create pipeline labels if they don't exist yet
# ---------------------------------------------------------------------------

def ensure_labels() -> None:
    label_specs = [
        (LABEL_READY,   "0075ca", "TestAgent: write tests for this issue"),
        (LABEL_TESTING, "e4e669", "CodeAgent: implement until tests pass"),
        (LABEL_DONE,    "0e8a16", "Pipeline complete"),
        (LABEL_FEATURE, "d93f0b", "Created by FeatureAgent"),
    ]
    from tools import create_github_label
    for name, color, desc in label_specs:
        create_github_label(name, color, desc)


# ---------------------------------------------------------------------------
# Agentic loop
# ---------------------------------------------------------------------------

def run_agent(prompt: str) -> None:
    client = anthropic.Anthropic()

    print("═" * 60)
    print("  FeatureAgent starting")
    print(f"  Prompt: {prompt}")
    print("═" * 60)

    ensure_labels()

    messages: list[dict] = [
        {
            "role": "user",
            "content": (
                f"Feature request: {prompt}\n\n"
                "Please analyse the codebase, check for duplicates, then create the "
                "necessary GitHub Issue(s) with the required structured body and labels."
            ),
        }
    ]

    iteration = 0
    while iteration < 30:
        iteration += 1
        print(f"\n[FeatureAgent] iteration {iteration}")

        response = client.messages.create(
            model=MODEL,
            max_tokens=8096,
            system=SYSTEM_PROMPT,
            tools=TOOLS,
            messages=messages,
        )

        for block in response.content:
            if hasattr(block, "text") and block.text.strip():
                print(f"[FeatureAgent] {block.text[:500]}{'…' if len(block.text) > 500 else ''}")

        if response.stop_reason == "end_turn":
            print("\n[FeatureAgent] Done — issues created and labeled.")
            break

        if response.stop_reason != "tool_use":
            print(f"[FeatureAgent] Unexpected stop_reason: {response.stop_reason}")
            break

        tool_results = []
        for block in response.content:
            if block.type != "tool_use":
                continue
            print(f"[FeatureAgent] → {block.name}({json.dumps(block.input)[:120]})")
            result = dispatch(block.name, block.input)
            short = result[:300] + "…" if len(result) > 300 else result
            print(f"[FeatureAgent] ← {short}")
            tool_results.append({
                "type": "tool_result",
                "tool_use_id": block.id,
                "content": result,
            })

        messages.append({"role": "assistant", "content": response.content})
        messages.append({"role": "user", "content": tool_results})
    else:
        print("[FeatureAgent] WARNING: reached max iterations.")
        sys.exit(1)


# ---------------------------------------------------------------------------
# Entry point
# ---------------------------------------------------------------------------

if __name__ == "__main__":
    if len(sys.argv) > 1:
        user_prompt = " ".join(sys.argv[1:])
    else:
        print("Enter feature request (or Ctrl+C to cancel):")
        user_prompt = input("> ").strip()
        if not user_prompt:
            print("No input provided.")
            sys.exit(1)

    run_agent(user_prompt)
