"""
Shared tool implementations for TestAgent and CodeAgent.
All file-system operations enforce access rules at the implementation level.
"""

from __future__ import annotations

import json
import os
import subprocess
from pathlib import Path
from typing import Any

PROJECT_ROOT = Path(__file__).parent.parent


# ---------------------------------------------------------------------------
# Low-level helpers
# ---------------------------------------------------------------------------

def _rel(path: str) -> Path:
    """Resolve a project-relative path safely (no path traversal)."""
    resolved = (PROJECT_ROOT / path).resolve()
    if not str(resolved).startswith(str(PROJECT_ROOT.resolve())):
        raise ValueError(f"Path traversal detected: {path}")
    return resolved


def _run(cmd: list[str], timeout: int = 300) -> dict[str, Any]:
    result = subprocess.run(
        cmd,
        cwd=PROJECT_ROOT,
        capture_output=True,
        text=True,
        timeout=timeout,
    )
    return {
        "returncode": result.returncode,
        "stdout": result.stdout[-6000:] if len(result.stdout) > 6000 else result.stdout,
        "stderr": result.stderr[-3000:] if len(result.stderr) > 3000 else result.stderr,
    }


# ---------------------------------------------------------------------------
# Tool: read_file
# ---------------------------------------------------------------------------

def read_file(path: str) -> str:
    try:
        p = _rel(path)
        if not p.exists():
            return f"ERROR: File not found: {path}"
        if p.stat().st_size > 500_000:
            return f"ERROR: File too large (>{500_000} bytes): {path}"
        return p.read_text(encoding="utf-8")
    except Exception as e:
        return f"ERROR: {e}"


# ---------------------------------------------------------------------------
# Tool: list_files
# ---------------------------------------------------------------------------

def list_files(directory: str) -> str:
    try:
        p = _rel(directory)
        if not p.exists():
            return f"ERROR: Directory not found: {directory}"
        files = sorted(p.rglob("*"))
        lines = [str(f.relative_to(PROJECT_ROOT)) for f in files if f.is_file()]
        return "\n".join(lines) if lines else "(empty)"
    except Exception as e:
        return f"ERROR: {e}"


# ---------------------------------------------------------------------------
# Tool: write_test_file  (TestAgent only — src/test/ enforced here)
# ---------------------------------------------------------------------------

def write_test_file(path: str, content: str) -> str:
    try:
        if not path.startswith("src/test/"):
            return f"ERROR: TestAgent may only write to src/test/ — got: {path}"
        p = _rel(path)
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(content, encoding="utf-8")
        return f"OK: Written {len(content)} bytes to {path}"
    except Exception as e:
        return f"ERROR: {e}"


# ---------------------------------------------------------------------------
# Tool: write_source_file  (CodeAgent only — src/main/ enforced here)
# ---------------------------------------------------------------------------

def write_source_file(path: str, content: str) -> str:
    try:
        if not path.startswith("src/main/"):
            return f"ERROR: CodeAgent may only write to src/main/ — got: {path}"
        p = _rel(path)
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(content, encoding="utf-8")
        return f"OK: Written {len(content)} bytes to {path}"
    except Exception as e:
        return f"ERROR: {e}"


# ---------------------------------------------------------------------------
# Tool: run_tests  (plain run, no coverage)
# ---------------------------------------------------------------------------

def run_tests() -> str:
    result = _run(["sbt", "--no-colors", "test"])
    passed = result["returncode"] == 0
    output = result["stdout"] + ("\n--- STDERR ---\n" + result["stderr"] if result["stderr"].strip() else "")
    return json.dumps({"passed": passed, "output": output})


# ---------------------------------------------------------------------------
# Tool: run_tests_with_coverage
# ---------------------------------------------------------------------------

def run_tests_with_coverage() -> str:
    result = _run(["sbt", "--no-colors", "coverage", "test", "coverageReport"])
    passed = result["returncode"] == 0
    output = result["stdout"] + ("\n--- STDERR ---\n" + result["stderr"] if result["stderr"].strip() else "")

    # Try to read summary from scoverage XML
    coverage_summary = _read_coverage_summary()

    return json.dumps({
        "passed": passed,
        "output": output,
        "coverage": coverage_summary,
    })


def _read_coverage_summary() -> dict:
    xml_path = PROJECT_ROOT / "target" / "scala-3.3.3" / "scoverage-report" / "scoverage.xml"
    if not xml_path.exists():
        return {"available": False}
    try:
        import xml.etree.ElementTree as ET
        tree = ET.parse(xml_path)
        root = tree.getroot()
        stmt_count = int(root.attrib.get("statement-count", 0))
        stmt_invoked = int(root.attrib.get("statements-invoked", 0))
        pct = round(stmt_invoked / stmt_count * 100, 1) if stmt_count > 0 else 0.0
        return {
            "available": True,
            "statement_count": stmt_count,
            "statements_invoked": stmt_invoked,
            "coverage_pct": pct,
        }
    except Exception as e:
        return {"available": False, "error": str(e)}


# ---------------------------------------------------------------------------
# Tool: write_test_plan  (TestAgent only)
# ---------------------------------------------------------------------------

def write_test_plan(plan: dict) -> str:
    try:
        p = PROJECT_ROOT / "test-plan.json"
        p.write_text(json.dumps(plan, indent=2), encoding="utf-8")
        count = len(plan.get("testCases", []))
        return f"OK: test-plan.json written with {count} test cases"
    except Exception as e:
        return f"ERROR: {e}"


# ---------------------------------------------------------------------------
# Tool: read_test_plan  (CodeAgent only)
# ---------------------------------------------------------------------------

def read_test_plan() -> str:
    try:
        p = PROJECT_ROOT / "test-plan.json"
        if not p.exists():
            return "ERROR: test-plan.json not found — run TestAgent first"
        return p.read_text(encoding="utf-8")
    except Exception as e:
        return f"ERROR: {e}"


# ---------------------------------------------------------------------------
# Tool: read_coverage_report  (CodeAgent only)
# ---------------------------------------------------------------------------

def read_coverage_report() -> str:
    summary = _read_coverage_summary()
    return json.dumps(summary, indent=2)


# ---------------------------------------------------------------------------
# GitHub CLI tools  (all agents)
# ---------------------------------------------------------------------------

def create_github_issue(title: str, body: str, labels: list[str]) -> str:
    """Create a GitHub issue; returns JSON with url and number."""
    try:
        cmd = ["gh", "issue", "create", "--title", title, "--body", body]
        for label in labels:
            cmd += ["--label", label]
        result = _run(cmd, timeout=30)
        if result["returncode"] != 0:
            return f"ERROR: {result['stderr']}"
        url = result["stdout"].strip().splitlines()[-1]
        number = url.split("/")[-1]
        return json.dumps({"url": url, "number": number})
    except Exception as e:
        return f"ERROR: {e}"


def list_github_issues(label: str = "", state: str = "open") -> str:
    """List GitHub issues, optionally filtered by label."""
    try:
        cmd = ["gh", "issue", "list", "--state", state, "--json",
               "number,title,labels,body,state", "--limit", "50"]
        if label:
            cmd += ["--label", label]
        result = _run(cmd, timeout=30)
        if result["returncode"] != 0:
            return f"ERROR: {result['stderr']}"
        return result["stdout"]
    except Exception as e:
        return f"ERROR: {e}"


def read_github_issue(number: int) -> str:
    """Read a single GitHub issue by number."""
    try:
        result = _run(
            ["gh", "issue", "view", str(number), "--json",
             "number,title,body,labels,state,comments"],
            timeout=30,
        )
        if result["returncode"] != 0:
            return f"ERROR: {result['stderr']}"
        return result["stdout"]
    except Exception as e:
        return f"ERROR: {e}"


def add_github_issue_label(number: int, label: str) -> str:
    """Add a label to a GitHub issue."""
    try:
        result = _run(["gh", "issue", "edit", str(number), "--add-label", label], timeout=30)
        if result["returncode"] != 0:
            return f"ERROR: {result['stderr']}"
        return f"OK: label '{label}' added to issue #{number}"
    except Exception as e:
        return f"ERROR: {e}"


def remove_github_issue_label(number: int, label: str) -> str:
    """Remove a label from a GitHub issue."""
    try:
        result = _run(["gh", "issue", "edit", str(number), "--remove-label", label], timeout=30)
        if result["returncode"] != 0:
            return f"ERROR: {result['stderr']}"
        return f"OK: label '{label}' removed from issue #{number}"
    except Exception as e:
        return f"ERROR: {e}"


def add_github_issue_comment(number: int, body: str) -> str:
    """Post a comment on a GitHub issue."""
    try:
        result = _run(["gh", "issue", "comment", str(number), "--body", body], timeout=30)
        if result["returncode"] != 0:
            return f"ERROR: {result['stderr']}"
        return f"OK: comment posted on issue #{number}"
    except Exception as e:
        return f"ERROR: {e}"


def create_github_label(name: str, color: str, description: str = "") -> str:
    """Create a GitHub label (idempotent — ignores 'already exists' errors)."""
    try:
        result = _run(
            ["gh", "label", "create", name, "--color", color, "--description", description,
             "--force"],
            timeout=30,
        )
        if result["returncode"] != 0:
            return f"ERROR: {result['stderr']}"
        return f"OK: label '{name}' ready"
    except Exception as e:
        return f"ERROR: {e}"
