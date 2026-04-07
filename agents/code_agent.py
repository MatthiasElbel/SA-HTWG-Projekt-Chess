#!/usr/bin/env python3
"""
CodeAgent — fixes src/main/ until all tests pass and coverage is 100%.

Modes:
  Standalone : python agents/code_agent.py
  Issue mode : python agents/code_agent.py --issue 7
               Reads Issue #7 for context, opens a PR that closes it,
               transitions label: tests-written → agent-done.

ACCESS RULES (enforced in tools.py):
  READ  : src/main/**  src/test/**  test-plan.json  GitHub Issues
  WRITE : src/main/** ONLY
  FORBIDDEN: src/test/** (write)
"""

from __future__ import annotations

import argparse
import json
import subprocess
import sys
from pathlib import Path
from typing import Any

import anthropic
from tools import (
    _read_coverage_summary,
    add_github_issue_comment,
    add_github_issue_label,
    list_files,
    read_coverage_report,
    read_file,
    read_github_issue,
    read_test_plan,
    remove_github_issue_label,
    run_tests_with_coverage,
    write_source_file,
)

MODEL        = "claude-opus-4-6"
MAX_CYCLES   = 10
PROJECT_ROOT = Path(__file__).parent.parent

SYSTEM_PROMPT = """You are a Scala developer. Fix src/main/ source code until all tests pass
and statement coverage reaches 100%.

═══════════════════════════════════════════════════════════
  STRICT ACCESS RULES — enforced at tool level:
  ✅ READ  : any file, GitHub issues
  ✅ WRITE : src/main/** ONLY
  ❌ NEVER write to src/test/** — the tool will reject it
═══════════════════════════════════════════════════════════

WORKFLOW (repeat until done):
1. read_test_plan()            — understand test contract
2. (If issue mode) read_github_issue() — understand intent
3. run_tests_with_coverage()   — current state
4. If ALL pass AND coverage = 100%: you are done → call finish()
5. Otherwise:
   a. Read failing test  →  understand what it expects
   b. Read matching source file  →  find the bug / missing code
   c. write_source_file()  →  fix it
   d. Goto 3

CODING RULES:
- Idiomatic Scala 3, immutable data, Option/Either for errors
- Keep existing public API — only fix implementations
- Never rename or remove public methods/classes
- Do NOT change method signatures
- After each write, re-run to confirm progress
- When done, call finish() — do NOT stop without calling it"""

# ---------------------------------------------------------------------------
# Tool definitions
# ---------------------------------------------------------------------------

TOOLS: list[dict] = [
    {
        "name": "list_files",
        "description": "List files recursively in a directory.",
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
        "name": "read_github_issue",
        "description": "Read a GitHub issue (feature description, acceptance criteria).",
        "input_schema": {
            "type": "object",
            "properties": {"number": {"type": "integer"}},
            "required": ["number"],
        },
    },
    {
        "name": "write_source_file",
        "description": "Overwrite a source file. Path MUST start with src/main/.",
        "input_schema": {
            "type": "object",
            "properties": {
                "path":    {"type": "string", "description": "src/main/scala/..."},
                "content": {"type": "string"},
            },
            "required": ["path", "content"],
        },
    },
    {
        "name": "run_tests_with_coverage",
        "description": "Run full test suite with coverage. Returns {passed, output, coverage}.",
        "input_schema": {"type": "object", "properties": {}},
    },
    {
        "name": "read_test_plan",
        "description": "Read test-plan.json from TestAgent.",
        "input_schema": {"type": "object", "properties": {}},
    },
    {
        "name": "read_coverage_report",
        "description": "Read scoverage summary JSON.",
        "input_schema": {"type": "object", "properties": {}},
    },
    {
        "name": "finish",
        "description": (
            "Call when ALL tests pass AND coverage = 100%. "
            "Provide a brief summary of what was changed."
        ),
        "input_schema": {
            "type": "object",
            "properties": {
                "summary": {
                    "type": "string",
                    "description": "What was implemented / fixed",
                },
                "files_changed": {
                    "type": "array",
                    "items": {"type": "string"},
                    "description": "List of src/main/ files that were modified",
                },
            },
            "required": ["summary", "files_changed"],
        },
    },
]


# ---------------------------------------------------------------------------
# Tool dispatcher
# ---------------------------------------------------------------------------

_finish_called: dict = {}


def dispatch(name: str, inputs: dict[str, Any]) -> str:
    global _finish_called
    match name:
        case "list_files":
            return list_files(inputs["directory"])
        case "read_file":
            return read_file(inputs["path"])
        case "read_github_issue":
            return read_github_issue(inputs["number"])
        case "write_source_file":
            return write_source_file(inputs["path"], inputs["content"])
        case "run_tests_with_coverage":
            return run_tests_with_coverage()
        case "read_test_plan":
            return read_test_plan()
        case "read_coverage_report":
            return read_coverage_report()
        case "finish":
            _finish_called["summary"] = inputs.get("summary", "")
            _finish_called["files_changed"] = inputs.get("files_changed", [])
            return "OK: finish acknowledged. Stop now."
        case _:
            return f"ERROR: Unknown tool: {name}"


# ---------------------------------------------------------------------------
# Git helpers
# ---------------------------------------------------------------------------

def _git(args: list[str]) -> subprocess.CompletedProcess:
    return subprocess.run(
        ["git"] + args, cwd=PROJECT_ROOT, capture_output=True, text=True
    )


def _commit_and_pr(issue_number: int | None, summary: str, files_changed: list[str]) -> str | None:
    """Stage changed src/main files, commit, push branch, optionally open PR."""
    _git(["config", "user.name",  "CodeAgent [bot]"])
    _git(["config", "user.email", "code-agent@chess-game.ci"])

    # Stage only src/main changes
    _git(["add", "src/main/"])
    status = _git(["status", "--short"])
    if not status.stdout.strip():
        print("[CodeAgent] No file changes to commit.")
        return None

    branch = f"ci/code-agent-issue-{issue_number}" if issue_number else "ci/code-agent-fix"
    _git(["checkout", "-b", branch])

    commit_msg = f"fix: {summary}"
    if issue_number:
        commit_msg += f"\n\nCloses #{issue_number}"
    _git(["commit", "-m", commit_msg])
    _git(["push", "origin", branch])

    # Open PR
    if issue_number:
        pr_body = (
            f"## Summary\n{summary}\n\n"
            f"Closes #{issue_number}\n\n"
            f"**Files changed:** {', '.join(files_changed)}\n\n"
            f"🤖 Generated by CodeAgent"
        )
        result = subprocess.run(
            ["gh", "pr", "create",
             "--title", f"fix: {summary}",
             "--body", pr_body,
             "--head", branch,
             "--base", "main"],
            cwd=PROJECT_ROOT, capture_output=True, text=True
        )
        if result.returncode == 0:
            url = result.stdout.strip().splitlines()[-1]
            print(f"[CodeAgent] PR opened: {url}")
            return url
        else:
            print(f"[CodeAgent] PR creation failed: {result.stderr}")
    return None


# ---------------------------------------------------------------------------
# Agentic loop
# ---------------------------------------------------------------------------

def run_agent(issue_number: int | None) -> None:
    global _finish_called
    client = anthropic.Anthropic()

    print("═" * 60)
    print(f"  CodeAgent starting  {'(issue #' + str(issue_number) + ')' if issue_number else '(standalone)'}")
    print("═" * 60)

    if issue_number:
        user_msg = (
            f"Read test-plan.json and GitHub Issue #{issue_number}, then run tests with coverage. "
            f"Fix src/main/ until all tests pass and coverage = 100%. "
            f"When done, call finish() with a summary."
        )
    else:
        user_msg = (
            "Read test-plan.json, run tests with coverage, then fix src/main/ "
            "until all tests pass and coverage = 100%. Call finish() when done."
        )

    for cycle in range(1, MAX_CYCLES + 1):
        print(f"\n[CodeAgent] === Fix cycle {cycle}/{MAX_CYCLES} ===")
        _finish_called = {}

        messages: list[dict] = [{"role": "user", "content": user_msg}]
        inner = 0

        while inner < 30:
            inner += 1

            response = client.messages.create(
                model=MODEL,
                max_tokens=8096,
                system=SYSTEM_PROMPT,
                tools=TOOLS,
                messages=messages,
            )

            for block in response.content:
                if hasattr(block, "text") and block.text.strip():
                    print(f"[CodeAgent] {block.text[:400]}{'…' if len(block.text) > 400 else ''}")

            stop = response.stop_reason

            tool_results = []
            for block in response.content:
                if block.type != "tool_use":
                    continue
                print(f"[CodeAgent] → {block.name}({json.dumps(block.input)[:120]})")
                result = dispatch(block.name, block.input)
                short = result[:300] + "…" if len(result) > 300 else result
                print(f"[CodeAgent] ← {short}")
                tool_results.append({
                    "type": "tool_result",
                    "tool_use_id": block.id,
                    "content": result,
                })

            messages.append({"role": "assistant", "content": response.content})
            if tool_results:
                messages.append({"role": "user", "content": tool_results})

            if _finish_called:
                print("[CodeAgent] finish() called — verifying…")
                break

            if stop == "end_turn":
                print("[CodeAgent] Claude stopped.")
                break
            if stop != "tool_use":
                print(f"[CodeAgent] Unexpected stop_reason: {stop}")
                break

        # Verify goal
        summary_obj = _read_coverage_summary()
        result_proc = subprocess.run(
            ["sbt", "--no-colors", "test"],
            cwd=PROJECT_ROOT, capture_output=True, text=True, timeout=300
        )
        all_pass = result_proc.returncode == 0
        cov_pct  = summary_obj.get("coverage_pct", 0.0)
        print(f"\n[CodeAgent] Verification: tests_pass={all_pass}, coverage={cov_pct}%")

        if all_pass and cov_pct >= 100.0:
            print("[CodeAgent] ✅ Goal achieved!")
            summary  = _finish_called.get("summary", "All tests pass, 100% coverage")
            changed  = _finish_called.get("files_changed", [])
            pr_url   = _commit_and_pr(issue_number, summary, changed)

            if issue_number:
                remove_github_issue_label(issue_number, "tests-written")
                add_github_issue_label(issue_number, "agent-done")
                comment = (
                    f"**CodeAgent** finished.\n\n"
                    f"{summary}\n\n"
                    f"Coverage: **{cov_pct}%**\n"
                    + (f"PR: {pr_url}" if pr_url else "")
                )
                add_github_issue_comment(issue_number, comment)

            sys.exit(0)

        if cycle == MAX_CYCLES:
            print(f"[CodeAgent] ❌ Max cycles reached. coverage={cov_pct}%")
            sys.exit(1)

        print(f"[CodeAgent] Not there yet ({cov_pct}%), starting cycle {cycle + 1}…")
        user_msg = (
            f"Still not passing. coverage={cov_pct}%, tests_pass={all_pass}. "
            "Run tests again, read failures carefully, fix src/main/, then call finish()."
        )


# ---------------------------------------------------------------------------
# Entry point
# ---------------------------------------------------------------------------

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="CodeAgent — fix source until tests pass")
    parser.add_argument("--issue", type=int, default=None,
                        help="GitHub Issue number (optional)")
    args = parser.parse_args()
    run_agent(args.issue)
