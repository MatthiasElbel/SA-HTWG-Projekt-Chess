#!/usr/bin/env python3
"""
dashboard.py — generates a unified HTML report combining:
  - ScalaTest JUnit XML  (target/test-reports/**/*.xml)
  - scoverage XML        (target/scala-3.3.3/scoverage-report/scoverage.xml)
  - test-plan.json       (produced by TestAgent)

Output: target/dashboard/index.html

Usage:
  python agents/dashboard.py
"""

from __future__ import annotations

import json
import os
import re
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field
from datetime import datetime
from pathlib import Path

PROJECT_ROOT = Path(__file__).parent.parent
OUT_DIR = PROJECT_ROOT / "target" / "dashboard"
SCOVERAGE_XML = PROJECT_ROOT / "target" / "scala-3.3.3" / "scoverage-report" / "scoverage.xml"
JUNIT_DIR = PROJECT_ROOT / "target" / "test-reports"
TEST_PLAN = PROJECT_ROOT / "test-plan.json"


# ---------------------------------------------------------------------------
# Data models
# ---------------------------------------------------------------------------

@dataclass
class TestCase:
    id: str
    suite: str
    name: str
    status: str          # "passed" | "failed" | "error" | "skipped" | "unknown"
    duration_ms: float
    failure_msg: str = ""
    plan_id: str = ""
    category: str = ""
    edge_case: bool = False


@dataclass
class FileCoverage:
    name: str
    package: str
    stmt_count: int
    stmt_invoked: int

    @property
    def pct(self) -> float:
        return round(self.stmt_invoked / self.stmt_count * 100, 1) if self.stmt_count else 0.0


# ---------------------------------------------------------------------------
# Parsers
# ---------------------------------------------------------------------------

def parse_junit_xml() -> list[TestCase]:
    """Parse all JUnit XML files produced by ScalaTest."""
    cases: list[TestCase] = []
    if not JUNIT_DIR.exists():
        return cases

    for xml_file in JUNIT_DIR.rglob("*.xml"):
        try:
            tree = ET.parse(xml_file)
            root = tree.getroot()
            suites = [root] if root.tag == "testsuite" else root.findall("testsuite")
            for suite in suites:
                suite_name = suite.attrib.get("name", xml_file.stem)
                for tc in suite.findall("testcase"):
                    name = tc.attrib.get("name", "?")
                    time_s = float(tc.attrib.get("time", "0") or "0")
                    failure = tc.find("failure")
                    error = tc.find("error")
                    skipped = tc.find("skipped")
                    if failure is not None:
                        status, msg = "failed", (failure.attrib.get("message", "") or failure.text or "")
                    elif error is not None:
                        status, msg = "error", (error.attrib.get("message", "") or error.text or "")
                    elif skipped is not None:
                        status, msg = "skipped", ""
                    else:
                        status, msg = "passed", ""
                    cases.append(TestCase(
                        id=f"{suite_name}.{name}",
                        suite=suite_name,
                        name=name,
                        status=status,
                        duration_ms=round(time_s * 1000, 1),
                        failure_msg=str(msg)[:300],
                    ))
        except Exception as e:
            print(f"  [dashboard] WARNING: could not parse {xml_file}: {e}")

    return cases


def parse_scoverage_xml() -> tuple[list[FileCoverage], dict]:
    """Parse scoverage.xml and return per-file coverage + summary."""
    files: list[FileCoverage] = []
    summary = {"statement_count": 0, "statements_invoked": 0, "coverage_pct": 0.0}

    if not SCOVERAGE_XML.exists():
        print(f"  [dashboard] WARNING: {SCOVERAGE_XML} not found — run 'sbt coverage test coverageReport' first")
        return files, summary

    try:
        tree = ET.parse(SCOVERAGE_XML)
        root = tree.getroot()
        total_stmts = int(root.attrib.get("statement-count", 0))
        total_invoked = int(root.attrib.get("statements-invoked", 0))

        for f in root.iter("file"):
            fname = f.attrib.get("name", "?")
            stmts = f.findall(".//statement")
            stmt_count = len(stmts)
            invoked = sum(1 for s in stmts if int(s.attrib.get("invocation-count", "0")) > 0)
            pkg = ".".join(Path(fname).parts[:-1]) if "/" in fname else ""
            files.append(FileCoverage(
                name=Path(fname).name,
                package=pkg,
                stmt_count=stmt_count,
                stmt_invoked=invoked,
            ))

        summary = {
            "statement_count": total_stmts,
            "statements_invoked": total_invoked,
            "coverage_pct": round(total_invoked / total_stmts * 100, 1) if total_stmts else 0.0,
        }
    except Exception as e:
        print(f"  [dashboard] WARNING: could not parse scoverage XML: {e}")

    return sorted(files, key=lambda f: f.name), summary


def load_test_plan() -> dict:
    if TEST_PLAN.exists():
        return json.loads(TEST_PLAN.read_text())
    return {"testCases": []}


def enrich_with_plan(cases: list[TestCase], plan: dict) -> None:
    """Match plan entries to parsed test cases by description substring."""
    plan_cases = {tc["description"]: tc for tc in plan.get("testCases", [])}
    for case in cases:
        for desc, plan_tc in plan_cases.items():
            if desc.lower() in case.name.lower() or case.name.lower() in desc.lower():
                case.plan_id = plan_tc.get("id", "")
                case.category = plan_tc.get("category", "")
                case.edge_case = plan_tc.get("edge_case", False)
                break


# ---------------------------------------------------------------------------
# HTML generation
# ---------------------------------------------------------------------------

def _badge(status: str) -> str:
    color = {"passed": "#22c55e", "failed": "#ef4444", "error": "#f97316",
             "skipped": "#94a3b8", "unknown": "#94a3b8"}.get(status, "#94a3b8")
    icon = {"passed": "✓", "failed": "✗", "error": "⚠", "skipped": "−"}.get(status, "?")
    return (
        f'<span style="background:{color};color:#fff;padding:2px 8px;'
        f'border-radius:4px;font-size:0.75rem;font-weight:600;">{icon} {status}</span>'
    )


def _cov_bar(pct: float) -> str:
    color = "#22c55e" if pct >= 90 else "#f59e0b" if pct >= 70 else "#ef4444"
    return (
        f'<div style="display:flex;align-items:center;gap:8px;">'
        f'<div style="flex:1;background:#e2e8f0;border-radius:4px;height:8px;">'
        f'<div style="width:{min(pct,100)}%;background:{color};height:8px;border-radius:4px;"></div>'
        f'</div><span style="font-size:0.8rem;min-width:42px;">{pct}%</span></div>'
    )


def generate_html(
    cases: list[TestCase],
    file_coverage: list[FileCoverage],
    cov_summary: dict,
    plan: dict,
) -> str:
    total = len(cases)
    passed = sum(1 for c in cases if c.status == "passed")
    failed = sum(1 for c in cases if c.status in ("failed", "error"))
    skipped = total - passed - failed
    cov_pct = cov_summary.get("coverage_pct", 0.0)
    generated_at = datetime.now().strftime("%Y-%m-%d %H:%M:%S")

    # ── summary cards ──────────────────────────────────────────────────────
    def card(label: str, value: str, color: str) -> str:
        return (
            f'<div style="background:#fff;border-radius:12px;padding:20px 28px;'
            f'box-shadow:0 1px 4px rgba(0,0,0,.08);border-left:4px solid {color};">'
            f'<div style="font-size:2rem;font-weight:700;color:{color};">{value}</div>'
            f'<div style="color:#64748b;font-size:0.85rem;margin-top:4px;">{label}</div>'
            f'</div>'
        )

    cards = "".join([
        card("Tests total", str(total), "#6366f1"),
        card("Passed", str(passed), "#22c55e"),
        card("Failed / Error", str(failed), "#ef4444"),
        card("Skipped", str(skipped), "#94a3b8"),
        card("Coverage", f"{cov_pct}%", "#22c55e" if cov_pct >= 90 else "#f59e0b" if cov_pct >= 70 else "#ef4444"),
    ])

    # ── test cases table ───────────────────────────────────────────────────
    def tc_row(c: TestCase) -> str:
        edge = '<span title="Edge case" style="font-size:0.7rem;color:#6366f1;">⬡</span>' if c.edge_case else ""
        plan_badge = (
            f'<code style="font-size:0.7rem;color:#6366f1;">{c.plan_id}</code>' if c.plan_id else ""
        )
        fail_detail = (
            f'<details style="margin-top:4px;"><summary style="cursor:pointer;font-size:0.75rem;'
            f'color:#ef4444;">detail</summary><pre style="font-size:0.7rem;white-space:pre-wrap;'
            f'color:#374151;">{c.failure_msg}</pre></details>'
            if c.failure_msg else ""
        )
        return (
            f"<tr>"
            f"<td>{plan_badge}</td>"
            f"<td style='font-size:0.8rem;color:#6b7280;'>{c.suite.split('.')[-1]}</td>"
            f"<td>{c.name}{edge}{fail_detail}</td>"
            f"<td>{_badge(c.status)}</td>"
            f"<td style='text-align:right;color:#64748b;font-size:0.8rem;'>{c.duration_ms} ms</td>"
            f"<td style='font-size:0.8rem;color:#94a3b8;'>{c.category}</td>"
            f"</tr>"
        )

    tc_rows = "\n".join(tc_row(c) for c in sorted(cases, key=lambda c: (c.status != "failed", c.suite, c.name)))

    # ── coverage table ─────────────────────────────────────────────────────
    def cov_row(f: FileCoverage) -> str:
        row_bg = "" if f.pct >= 90 else 'style="background:#fff7ed;"' if f.pct >= 70 else 'style="background:#fef2f2;"'
        return (
            f"<tr {row_bg}>"
            f"<td><strong>{f.name}</strong></td>"
            f"<td style='font-size:0.8rem;color:#6b7280;'>{f.package}</td>"
            f"<td>{_cov_bar(f.pct)}</td>"
            f"<td style='text-align:right;color:#64748b;font-size:0.8rem;'>{f.stmt_invoked}/{f.stmt_count}</td>"
            f"</tr>"
        )

    cov_rows = "\n".join(cov_row(f) for f in sorted(file_coverage, key=lambda f: f.pct))

    # ── assemble full page ─────────────────────────────────────────────────
    return f"""<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Chess Game — Test &amp; Coverage Dashboard</title>
  <style>
    *, *::before, *::after {{ box-sizing: border-box; margin: 0; padding: 0; }}
    body {{ font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
            background: #f8fafc; color: #1e293b; line-height: 1.5; }}
    header {{ background: linear-gradient(135deg,#1e293b 0%,#334155 100%);
              color: #fff; padding: 32px 48px; }}
    header h1 {{ font-size: 1.6rem; font-weight: 700; }}
    header p  {{ color: #94a3b8; font-size: 0.9rem; margin-top: 4px; }}
    main {{ max-width: 1200px; margin: 0 auto; padding: 32px 24px; }}
    .cards {{ display: grid; grid-template-columns: repeat(auto-fit,minmax(160px,1fr)); gap:16px; margin-bottom:32px; }}
    h2 {{ font-size: 1.1rem; font-weight: 600; margin: 32px 0 12px; color: #334155;
          border-bottom: 2px solid #e2e8f0; padding-bottom: 8px; }}
    table {{ width: 100%; border-collapse: collapse; background: #fff;
             border-radius: 10px; overflow: hidden; box-shadow: 0 1px 4px rgba(0,0,0,.07); }}
    th {{ background: #f1f5f9; padding: 10px 14px; text-align: left;
          font-size: 0.8rem; font-weight: 600; color: #475569; text-transform: uppercase;
          letter-spacing: .04em; }}
    td {{ padding: 9px 14px; border-bottom: 1px solid #f1f5f9; vertical-align: top; }}
    tr:last-child td {{ border-bottom: none; }}
    tr:hover td {{ background: #f8fafc; }}
    input#search {{ padding: 8px 14px; border: 1px solid #e2e8f0; border-radius: 8px;
                   font-size: 0.9rem; width: 300px; margin-bottom: 12px; outline: none; }}
    input#search:focus {{ border-color: #6366f1; box-shadow: 0 0 0 3px rgba(99,102,241,.15); }}
    footer {{ text-align:center; padding: 24px; color:#94a3b8; font-size:0.8rem; }}
  </style>
</head>
<body>
<header>
  <h1>♟ Chess Game — Test &amp; Coverage Dashboard</h1>
  <p>Generated {generated_at} &nbsp;·&nbsp; TestAgent + CodeAgent</p>
</header>
<main>
  <div class="cards">{cards}</div>

  <h2>Test Cases</h2>
  <input id="search" type="text" placeholder="Filter by name or suite…" oninput="filterTable()" />
  <table id="tc-table">
    <thead>
      <tr>
        <th>Plan ID</th><th>Suite</th><th>Test Name</th>
        <th>Status</th><th>Duration</th><th>Category</th>
      </tr>
    </thead>
    <tbody id="tc-body">
      {tc_rows}
    </tbody>
  </table>

  <h2>Coverage by File</h2>
  <table>
    <thead>
      <tr><th>File</th><th>Package</th><th>Coverage</th><th>Statements</th></tr>
    </thead>
    <tbody>
      {cov_rows}
    </tbody>
  </table>
</main>
<footer>Generated by <strong>dashboard.py</strong> &nbsp;·&nbsp; chess-game project</footer>

<script>
function filterTable() {{
  const q = document.getElementById('search').value.toLowerCase();
  const rows = document.querySelectorAll('#tc-body tr');
  rows.forEach(r => {{
    r.style.display = r.textContent.toLowerCase().includes(q) ? '' : 'none';
  }});
}}
</script>
</body>
</html>"""


# ---------------------------------------------------------------------------
# Entry point
# ---------------------------------------------------------------------------

def main() -> None:
    print("[dashboard] Parsing test results…")
    cases = parse_junit_xml()
    print(f"  Found {len(cases)} test cases in JUnit XML")

    print("[dashboard] Parsing coverage…")
    file_coverage, cov_summary = parse_scoverage_xml()
    print(f"  Coverage: {cov_summary.get('coverage_pct', '?')}%  ({len(file_coverage)} files)")

    plan = load_test_plan()
    enrich_with_plan(cases, plan)

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    html = generate_html(cases, file_coverage, cov_summary, plan)
    out_file = OUT_DIR / "index.html"
    out_file.write_text(html, encoding="utf-8")
    print(f"\n[dashboard] ✅ Report written to {out_file.relative_to(PROJECT_ROOT)}")
    print(f"  Open with: xdg-open {out_file}  (or your browser)")


if __name__ == "__main__":
    main()
