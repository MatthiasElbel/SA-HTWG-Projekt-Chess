#!/usr/bin/env python3
"""
TestAgent — reads chess source code and writes comprehensive ScalaTest WordSpec tests.

Modes:
  Standalone : python agents/test_agent.py
               Reads all of src/main/, writes full test suite.

  Issue mode : python agents/test_agent.py --issue 7
               Reads Issue #7 for acceptance criteria, writes targeted tests,
               then transitions the issue label: ready-for-tests → tests-written.

ACCESS RULES (enforced in tools.py):
  READ  : src/main/**  src/test/**  build.sbt  GitHub Issues
  WRITE : src/test/**  test-plan.json
  FORBIDDEN: src/main/** (write)
"""

from __future__ import annotations

import argparse
import json
import sys
from typing import Any

import anthropic
from tools import (
    add_github_issue_comment,
    add_github_issue_label,
    list_files,
    read_file,
    read_github_issue,
    read_test_plan,
    remove_github_issue_label,
    run_tests,
    write_test_file,
    write_test_plan,
)

MODEL = "claude-opus-4-6"

SYSTEM_PROMPT_BASE = """You are a Scala/ScalaTest specialist. Your ONLY job is to write tests.

═══════════════════════════════════════════════════════════
  STRICT ACCESS RULES — enforced at tool level:
  ✅ READ  : any file, GitHub issues
  ✅ WRITE : src/test/** and test-plan.json ONLY
  ❌ NEVER write to src/main/** — the tool will reject it
═══════════════════════════════════════════════════════════

TEST WRITING RULES:
- Use ScalaTest WordSpec + Matchers (already in build.sbt)
- Package mirrors src/main (chess.model → chess.model in tests)
- One `it("should ...")` block per logical scenario / edge case
- Cover ALL public methods and ALL branches
- 100% statement coverage goal — every line of src/main/ must be exercised
- Test BOTH happy path AND error cases (Either.Left, None)
- Every test name must be unique and descriptive

EDGE CASES (non-exhaustive):
- Pawn: single/double advance, diagonal capture, en passant, promotion (all 4 pieces)
- Knight: all 8 L-shapes, board-edge clipping
- Bishop/Rook/Queen: ray blocked by own piece, stops at enemy capture
- King: normal moves, castling (kingside + queenside, revoked rights),
        cannot castle through/into check, cannot castle while in check
- Check detection: direct, discovered, self-check (move filtered out)
- Checkmate / Stalemate / 50-move draw
- Parser: valid coordinate, valid shorthand, invalid input
- Controller: ambiguous move, observer notification, reset

TEST PLAN FORMAT (write_test_plan expects this shape):
{
  "version": "1.0",
  "generated_by": "TestAgent",
  "issue_number": null,
  "testCases": [
    {
      "id": "TC001",
      "suite": "MoveValidatorSpec",
      "file": "src/test/scala/chess/model/MoveValidatorSpec.scala",
      "description": "Pawn should advance one square",
      "category": "MoveValidator",
      "edge_case": false
    }
  ]
}

Workflow:
1. (If issue mode) read_github_issue() — use Acceptance Criteria to guide tests
2. list_files("src/main/scala") + read relevant source files
3. Write test files systematically per component
4. run_tests() to verify compilation and basic pass
5. Fix any compilation errors (never touch src/main/)
6. write_test_plan() with all TestCase IDs
7. (If issue mode) update_issue_status() — move label to "tests-written"
"""

# ---------------------------------------------------------------------------
# Tool definitions
# ---------------------------------------------------------------------------

TOOLS: list[dict] = [
    {
        "name": "list_files",
        "description": "List all files recursively in a directory.",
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
        "description": "Read a GitHub issue by number (acceptance criteria, notes).",
        "input_schema": {
            "type": "object",
            "properties": {"number": {"type": "integer"}},
            "required": ["number"],
        },
    },
    {
        "name": "write_test_file",
        "description": "Write a Scala test file. Path MUST start with src/test/.",
        "input_schema": {
            "type": "object",
            "properties": {
                "path":    {"type": "string", "description": "src/test/scala/..."},
                "content": {"type": "string"},
            },
            "required": ["path", "content"],
        },
    },
    {
        "name": "run_tests",
        "description": "Compile and run the full test suite. Returns pass/fail + output.",
        "input_schema": {"type": "object", "properties": {}},
    },
    {
        "name": "write_test_plan",
        "description": "Write test-plan.json with all TestCase IDs. Call this last.",
        "input_schema": {
            "type": "object",
            "properties": {"plan": {"type": "object"}},
            "required": ["plan"],
        },
    },
    {
        "name": "read_test_plan",
        "description": "Read the current test-plan.json.",
        "input_schema": {"type": "object", "properties": {}},
    },
    {
        "name": "update_issue_status",
        "description": (
            "Transition an issue from 'ready-for-tests' → 'tests-written' "
            "and post a summary comment. Call this after write_test_plan()."
        ),
        "input_schema": {
            "type": "object",
            "properties": {
                "number":  {"type": "integer", "description": "Issue number"},
                "summary": {"type": "string",  "description": "Short summary of what was tested"},
            },
            "required": ["number", "summary"],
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
        case "read_github_issue":
            return read_github_issue(inputs["number"])
        case "write_test_file":
            return write_test_file(inputs["path"], inputs["content"])
        case "run_tests":
            return run_tests()
        case "write_test_plan":
            return write_test_plan(inputs["plan"])
        case "read_test_plan":
            return read_test_plan()
        case "update_issue_status":
            n = inputs["number"]
            summary = inputs["summary"]
            remove_github_issue_label(n, "ready-for-tests")
            add_github_issue_label(n, "tests-written")
            comment = (
                f"**TestAgent** finished writing tests.\n\n{summary}\n\n"
                f"Label updated: `ready-for-tests` → `tests-written`\n"
                f"CodeAgent will now pick this up."
            )
            return add_github_issue_comment(n, comment)
        case _:
            return f"ERROR: Unknown tool: {name}"


# ---------------------------------------------------------------------------
# Agentic loop
# ---------------------------------------------------------------------------

def run_agent(issue_number: int | None) -> None:
    client = anthropic.Anthropic()

    print("═" * 60)
    print(f"  TestAgent starting  {'(issue #' + str(issue_number) + ')' if issue_number else '(standalone)'}")
    print("═" * 60)

    if issue_number:
        user_msg = (
            f"Read GitHub Issue #{issue_number} for the acceptance criteria, then read the "
            f"relevant source files, write comprehensive WordSpec tests that satisfy all "
            f"acceptance criteria and cover all edge cases. Aim for 100% coverage. "
            f"When done: write test-plan.json, then call update_issue_status(#{issue_number})."
        )
    else:
        user_msg = (
            "Read all source files in src/main/scala, then write comprehensive WordSpec tests "
            "covering every edge case to achieve 100% statement coverage. "
            "When done, run the tests and write test-plan.json."
        )

    messages: list[dict] = [{"role": "user", "content": user_msg}]
    iteration = 0

    while iteration < 50:
        iteration += 1
        print(f"\n[TestAgent] iteration {iteration}")

        response = client.messages.create(
            model=MODEL,
            max_tokens=8096,
            system=SYSTEM_PROMPT_BASE,
            tools=TOOLS,
            messages=messages,
        )

        for block in response.content:
            if hasattr(block, "text") and block.text.strip():
                print(f"[TestAgent] {block.text[:300]}{'…' if len(block.text) > 300 else ''}")

        if response.stop_reason == "end_turn":
            print("\n[TestAgent] Finished.")
            break

        if response.stop_reason != "tool_use":
            print(f"[TestAgent] Unexpected stop_reason: {response.stop_reason}")
            break

        tool_results = []
        for block in response.content:
            if block.type != "tool_use":
                continue
            print(f"[TestAgent] → {block.name}({json.dumps(block.input)[:120]})")
            result = dispatch(block.name, block.input)
            short = result[:200] + "…" if len(result) > 200 else result
            print(f"[TestAgent] ← {short}")
            tool_results.append({
                "type": "tool_result",
                "tool_use_id": block.id,
                "content": result,
            })

        messages.append({"role": "assistant", "content": response.content})
        messages.append({"role": "user", "content": tool_results})
    else:
        print("[TestAgent] WARNING: reached max iterations.")
        sys.exit(1)


# ---------------------------------------------------------------------------
# Entry point
# ---------------------------------------------------------------------------

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="TestAgent — write WordSpec tests")
    parser.add_argument("--issue", type=int, default=None,
                        help="GitHub Issue number to focus on (optional)")
    args = parser.parse_args()
    run_agent(args.issue)
