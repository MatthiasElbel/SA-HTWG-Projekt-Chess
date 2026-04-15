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
BACKLOG_JSON = PROJECT_ROOT / "backlog.json"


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
    timestamp: str = ""  # ISO timestamp from testsuite element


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
                suite_ts = suite.attrib.get("timestamp", "")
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
                        timestamp=suite_ts,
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


def load_backlog() -> dict:
    if BACKLOG_JSON.exists():
        return json.loads(BACKLOG_JSON.read_text())
    return {"tickets": []}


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
# HTML generation helpers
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


def _card(label: str, value: str, color: str) -> str:
    return (
        f'<div style="background:#fff;border-radius:12px;padding:20px 28px;'
        f'box-shadow:0 1px 4px rgba(0,0,0,.08);border-left:4px solid {color};">'
        f'<div style="font-size:2rem;font-weight:700;color:{color};">{value}</div>'
        f'<div style="color:#64748b;font-size:0.85rem;margin-top:4px;">{label}</div>'
        f'</div>'
    )


def _escape(s: str) -> str:
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace('"', "&quot;").replace("'", "&#39;")


# ---------------------------------------------------------------------------
# Section: Test Cases tab
# ---------------------------------------------------------------------------

def _build_test_cases_section(cases: list[TestCase], cov_pct: float) -> str:
    total = len(cases)
    passed = sum(1 for c in cases if c.status == "passed")
    failed = sum(1 for c in cases if c.status in ("failed", "error"))
    skipped = total - passed - failed
    pass_rate = round(passed / total * 100, 1) if total else 0.0

    # ── summary cards ─────────────────────────────────────────────────────
    cards = "".join([
        _card("Tests total", str(total), "#6366f1"),
        _card("Passed", str(passed), "#22c55e"),
        _card("Failed / Error", str(failed), "#ef4444" if failed else "#22c55e"),
        _card("Skipped", str(skipped), "#94a3b8"),
        _card("Pass rate", f"{pass_rate}%", "#22c55e" if pass_rate >= 95 else "#f59e0b" if pass_rate >= 80 else "#ef4444"),
        _card("Coverage", f"{cov_pct}%", "#22c55e" if cov_pct >= 90 else "#f59e0b" if cov_pct >= 70 else "#ef4444"),
    ])

    # ── build modal JSON data ──────────────────────────────────────────────
    modal_data_entries = []
    for c in cases:
        safe_id = _escape(c.id)
        entry = {
            "id": c.id,
            "suite": c.suite.split(".")[-1],
            "fullSuite": c.suite,
            "name": c.name,
            "status": c.status,
            "duration": c.duration_ms,
            "timestamp": c.timestamp,
            "failureMsg": c.failure_msg,
            "planId": c.plan_id,
            "category": c.category,
            "edgeCase": c.edge_case,
        }
        modal_data_entries.append(json.dumps(entry))
    modal_data_js = "[" + ",\n".join(modal_data_entries) + "]"

    # ── group by suite ─────────────────────────────────────────────────────
    from collections import defaultdict
    suites: dict[str, list[TestCase]] = defaultdict(list)
    for c in cases:
        suites[c.suite].append(c)

    suite_blocks = []
    for suite_name in sorted(suites.keys()):
        suite_cases = sorted(suites[suite_name], key=lambda c: (c.status != "failed", c.name))
        s_total = len(suite_cases)
        s_passed = sum(1 for c in suite_cases if c.status == "passed")
        s_failed = sum(1 for c in suite_cases if c.status in ("failed", "error"))
        short_name = suite_name.split(".")[-1]

        status_color = "#22c55e" if s_failed == 0 else "#ef4444"
        suite_summary = f'<span style="color:{status_color};font-weight:600;">{s_passed}/{s_total}</span>'
        if s_failed:
            suite_summary += f' <span style="color:#ef4444;font-size:0.8rem;">({s_failed} failed)</span>'

        rows = []
        for c in suite_cases:
            row_color = ""
            if c.status in ("failed", "error"):
                row_color = 'style="background:#fef2f2;"'
            edge = ' <span title="Edge case" style="font-size:0.7rem;color:#6366f1;margin-left:4px;">⬡</span>' if c.edge_case else ""
            plan_badge = f'<code style="font-size:0.7rem;color:#6366f1;margin-right:6px;">{_escape(c.plan_id)}</code>' if c.plan_id else ""
            cat = f'<span style="font-size:0.75rem;color:#94a3b8;">{_escape(c.category)}</span>' if c.category else ""
            safe_case_id = _escape(c.id).replace("'", "\\'")
            rows.append(
                f'<tr {row_color} onclick="openModal(\'{safe_case_id}\')" style="cursor:pointer;">'
                f'<td>{plan_badge}{_escape(c.name)}{edge}</td>'
                f'<td style="width:110px;">{_badge(c.status)}</td>'
                f'<td style="width:90px;text-align:right;color:#64748b;font-size:0.8rem;">{c.duration_ms} ms</td>'
                f'<td style="width:120px;">{cat}</td>'
                f'</tr>'
            )

        suite_id = re.sub(r"[^a-zA-Z0-9]", "_", suite_name)
        suite_blocks.append(f"""
<div class="suite-block">
  <div class="suite-header" onclick="toggleSuite('{suite_id}')">
    <span class="suite-toggle" id="toggle-{suite_id}">▶</span>
    <strong>{_escape(short_name)}</strong>
    <span style="color:#6b7280;font-size:0.8rem;margin-left:8px;">{_escape(suite_name)}</span>
    <span style="margin-left:auto;">{suite_summary}</span>
  </div>
  <div class="suite-body" id="body-{suite_id}" style="display:none;">
    <table>
      <thead><tr>
        <th>Test Name</th><th>Status</th><th>Duration</th><th>Category</th>
      </tr></thead>
      <tbody>{"".join(rows)}</tbody>
    </table>
  </div>
</div>""")

    return f"""
<div class="cards">{cards}</div>

<div style="display:flex;align-items:center;gap:12px;margin:32px 0 12px;">
  <h2 style="margin:0;border:none;padding:0;">Test Cases</h2>
  <input id="tc-search" type="text" placeholder="Filter suites or test names…"
    oninput="filterSuites()" style="margin-left:auto;" />
  <button onclick="expandAll()" class="btn-sm">Expand all</button>
  <button onclick="collapseAll()" class="btn-sm">Collapse all</button>
</div>

<div id="suites-container">
{"".join(suite_blocks)}
</div>

<!-- Modal overlay -->
<div id="modal-overlay" onclick="closeModal()" style="display:none;position:fixed;inset:0;background:rgba(0,0,0,.45);z-index:1000;"></div>
<div id="modal" style="display:none;position:fixed;top:50%;left:50%;transform:translate(-50%,-50%);
  background:#fff;border-radius:14px;box-shadow:0 8px 40px rgba(0,0,0,.2);
  padding:32px 36px;min-width:480px;max-width:680px;width:90vw;z-index:1001;max-height:80vh;overflow-y:auto;">
  <button onclick="closeModal()" style="position:absolute;top:14px;right:18px;background:none;
    border:none;font-size:1.3rem;cursor:pointer;color:#94a3b8;">✕</button>
  <div id="modal-content"></div>
</div>

<script>
const TC_DATA = {modal_data_js};
const tcMap = {{}};
TC_DATA.forEach(t => tcMap[t.id] = t);

function openModal(id) {{
  const t = tcMap[id];
  if (!t) return;
  const statusColors = {{passed:"#22c55e",failed:"#ef4444",error:"#f97316",skipped:"#94a3b8"}};
  const color = statusColors[t.status] || "#94a3b8";
  const icon = {{passed:"✓",failed:"✗",error:"⚠",skipped:"−"}}[t.status] || "?";
  const badge = `<span style="background:${{color}};color:#fff;padding:3px 10px;border-radius:5px;
    font-size:0.8rem;font-weight:600;">${{icon}} ${{t.status}}</span>`;
  const failBlock = t.failureMsg
    ? `<div style="margin-top:16px;"><div style="font-size:0.8rem;font-weight:600;color:#ef4444;margin-bottom:6px;">Failure Detail</div>
       <pre style="background:#fef2f2;border:1px solid #fecaca;border-radius:8px;padding:12px;
       font-size:0.75rem;white-space:pre-wrap;color:#374151;">${{t.failureMsg}}</pre></div>`
    : '';
  const planRow = t.planId ? `<tr><td style="color:#6b7280;">Plan ID</td><td><code style="color:#6366f1;">${{t.planId}}</code></td></tr>` : '';
  const catRow = t.category ? `<tr><td style="color:#6b7280;">Category</td><td>${{t.category}}</td></tr>` : '';
  const edgeRow = t.edgeCase ? `<tr><td style="color:#6b7280;">Edge case</td><td><span style="color:#6366f1;">⬡ yes</span></td></tr>` : '';
  document.getElementById('modal-content').innerHTML = `
    <div style="font-size:1rem;font-weight:700;color:#1e293b;margin-bottom:16px;padding-right:24px;">${{t.name}}</div>
    <table style="width:100%;box-shadow:none;border-radius:0;margin-bottom:0;">
      <tbody>
        <tr><td style="color:#6b7280;width:130px;padding:6px 0;">Status</td><td style="padding:6px 0;">${{badge}}</td></tr>
        <tr><td style="color:#6b7280;padding:6px 0;">Suite</td><td style="padding:6px 0;">${{t.suite}}</td></tr>
        <tr><td style="color:#6b7280;padding:6px 0;">Full suite</td><td style="padding:6px 0;font-size:0.8rem;color:#64748b;">${{t.fullSuite}}</td></tr>
        <tr><td style="color:#6b7280;padding:6px 0;">Last run</td><td style="padding:6px 0;">${{t.timestamp || '—'}}</td></tr>
        <tr><td style="color:#6b7280;padding:6px 0;">Duration</td><td style="padding:6px 0;">${{t.duration}} ms</td></tr>
        ${{planRow}}${{catRow}}${{edgeRow}}
      </tbody>
    </table>
    ${{failBlock}}
  `;
  document.getElementById('modal-overlay').style.display = 'block';
  document.getElementById('modal').style.display = 'block';
}}

function closeModal() {{
  document.getElementById('modal-overlay').style.display = 'none';
  document.getElementById('modal').style.display = 'none';
}}

document.addEventListener('keydown', e => {{ if (e.key === 'Escape') closeModal(); }});

function toggleSuite(id) {{
  const body = document.getElementById('body-' + id);
  const toggle = document.getElementById('toggle-' + id);
  const open = body.style.display !== 'none';
  body.style.display = open ? 'none' : 'block';
  toggle.textContent = open ? '▶' : '▼';
}}

function expandAll() {{
  document.querySelectorAll('.suite-body').forEach(b => b.style.display = 'block');
  document.querySelectorAll('.suite-toggle').forEach(t => t.textContent = '▼');
}}

function collapseAll() {{
  document.querySelectorAll('.suite-body').forEach(b => b.style.display = 'none');
  document.querySelectorAll('.suite-toggle').forEach(t => t.textContent = '▶');
}}

function filterSuites() {{
  const q = document.getElementById('tc-search').value.toLowerCase();
  document.querySelectorAll('.suite-block').forEach(block => {{
    const rows = block.querySelectorAll('tbody tr');
    let anyVisible = false;
    const header = block.querySelector('.suite-header').textContent.toLowerCase();
    rows.forEach(r => {{
      const match = !q || r.textContent.toLowerCase().includes(q) || header.includes(q);
      r.style.display = match ? '' : 'none';
      if (match) anyVisible = true;
    }});
    block.style.display = (!q || anyVisible || header.includes(q)) ? '' : 'none';
    if (q && anyVisible) {{
      const id = block.querySelector('.suite-toggle').id.replace('toggle-', '');
      document.getElementById('body-' + id).style.display = 'block';
      document.getElementById('toggle-' + id).textContent = '▼';
    }}
  }});
}}
</script>
"""


# ---------------------------------------------------------------------------
# Section: Backlog tab
# ---------------------------------------------------------------------------

STATUS_COLORS = {
    "open":          "#6366f1",
    "in-progress":   "#f59e0b",
    "tests-written": "#3b82f6",
    "done":          "#22c55e",
}

STATUS_LABELS = {
    "open":          "Open",
    "in-progress":   "In Progress",
    "tests-written": "Tests Written",
    "done":          "Done",
}


def _ticket_status_badge(status: str) -> str:
    color = STATUS_COLORS.get(status, "#94a3b8")
    label = STATUS_LABELS.get(status, status)
    return (
        f'<span style="background:{color};color:#fff;padding:2px 10px;'
        f'border-radius:99px;font-size:0.75rem;font-weight:600;">{label}</span>'
    )


_STOP = {
    "should", "return", "a", "an", "the", "for", "in", "of", "to", "be", "as",
    "is", "with", "when", "all", "and", "or", "not", "from", "that", "by", "its",
    "which", "can", "also", "any", "some", "have", "via", "on", "at", "if", "no",
    "3", "two", "one", "same",
}


def _tokenize(s: str) -> frozenset[str]:
    """Split camelCase, acronyms (FEN/PENG), chess squares, into lowercase tokens."""
    # Order matters: chess squares first, then acronyms, then camelCase words, then numbers
    tokens = re.findall(r'[a-h][1-8]|[A-Z]{2,}(?![a-z])|[A-Z]?[a-z]+|[0-9]+', s)
    result: set[str] = set()
    for t in tokens:
        tl = t.lower()
        if tl in _STOP or len(tl) <= 1:
            continue
        result.add(tl)
        # add plural base form so "parsers" matches "parser"
        if tl.endswith("s") and len(tl) > 3:
            result.add(tl[:-1])
    return frozenset(result)


def _best_match(desc: str, indexed: list[tuple[frozenset, TestCase]], threshold: float = 0.35) -> TestCase | None:
    """Return the TestCase with highest Jaccard similarity to desc, or None if below threshold."""
    desc_tok = _tokenize(desc)
    if not desc_tok:
        return None
    best_score, best_tc = 0.0, None
    for name_tok, tc in indexed:
        if not name_tok:
            continue
        inter = len(desc_tok & name_tok)
        union = len(desc_tok | name_tok)
        score = inter / union if union else 0.0
        if score > best_score:
            best_score, best_tc = score, tc
    return best_tc if best_score >= threshold else None


def _build_backlog_section(backlog: dict, cases: list[TestCase]) -> str:
    tickets = backlog.get("tickets", [])

    # Pre-index all test cases by their tokenised name for fast similarity lookup
    indexed: list[tuple[frozenset, TestCase]] = [(_tokenize(c.name), c) for c in cases]

    # Summary cards per status
    from collections import Counter
    counts = Counter(t.get("status", "open") for t in tickets)
    stat_order = ["open", "in-progress", "tests-written", "done"]
    cards = "".join(
        _card(STATUS_LABELS.get(s, s), str(counts.get(s, 0)), STATUS_COLORS.get(s, "#94a3b8"))
        for s in stat_order
    ) + _card("Total", str(len(tickets)), "#6366f1")

    def _tc_pill(desc: str) -> str:
        tc = _best_match(desc, indexed)
        if tc:
            color = {"passed": "#22c55e", "failed": "#ef4444", "error": "#f97316",
                     "skipped": "#94a3b8"}.get(tc.status, "#94a3b8")
            icon = {"passed": "✓", "failed": "✗", "error": "⚠", "skipped": "−"}.get(tc.status, "?")
            tip = f"{tc.status} · {tc.duration_ms} ms · matched: {tc.name}"
            return (
                f'<li style="margin:3px 0;" title="{_escape(tip)}">'
                f'<span style="display:inline-block;width:18px;height:18px;border-radius:50%;'
                f'background:{color};color:#fff;font-size:0.65rem;font-weight:700;'
                f'text-align:center;line-height:18px;margin-right:6px;">{icon}</span>'
                f'{_escape(desc)}'
                f'</li>'
            )
        return f'<li style="margin:3px 0;color:#94a3b8;" title="no matching test found">{_escape(desc)}</li>'

    # Sort: open first, then in-progress, tests-written, done — by id desc within group
    order_map = {s: i for i, s in enumerate(stat_order)}
    sorted_tickets = sorted(tickets, key=lambda t: (order_map.get(t.get("status", "open"), 99), -t.get("id", 0)))

    blocks = []
    for t in sorted_tickets:
        tid = t.get("id", "?")
        title = t.get("title", "")
        description = t.get("description", "")
        status = t.get("status", "open")
        created = t.get("created_at", "")[:10]
        updated = t.get("updated_at", "")[:10]
        criteria = t.get("acceptance_criteria", [])
        files = t.get("affected_files", [])
        test_cases_list = t.get("test_cases", [])
        new_api = t.get("new_api", "")
        notes = t.get("notes", "")

        # Test coverage for this ticket — match each planned test to actual JUnit result
        matched_tcs = [_best_match(d, indexed) for d in test_cases_list]
        matched = [tc for tc in matched_tcs if tc is not None]
        tc_passed = sum(1 for tc in matched if tc.status == "passed")
        tc_failed = sum(1 for tc in matched if tc.status in ("failed", "error"))
        tc_matched = len(matched)
        tc_total = len(test_cases_list)

        tc_summary = ""
        if tc_total:
            tc_unmatched = tc_total - tc_matched
            tc_col = "#22c55e" if tc_failed == 0 and tc_matched > 0 else "#ef4444" if tc_failed else "#94a3b8"
            tip = f"{tc_passed} passing · {tc_failed} failing · {tc_unmatched} not yet implemented"
            missing_note = (
                f' <span style="color:#f59e0b;font-size:0.75rem;">·  {tc_unmatched} not impl.</span>'
                if tc_unmatched else ""
            )
            tc_summary = (
                f'<span style="margin-left:12px;font-size:0.8rem;color:{tc_col};" title="{tip}">'
                f'🧪 {tc_passed}/{tc_total} passing</span>{missing_note}'
            )

        crit_html = "".join(
            f'<li style="margin:3px 0;">{_escape(c)}</li>' for c in criteria
        )
        files_html = "".join(
            f'<li style="margin:2px 0;font-size:0.8rem;font-family:monospace;color:#475569;">{_escape(f)}</li>'
            for f in files
        )
        tc_html = "".join(_tc_pill(d) for d in test_cases_list)
        api_html = (
            f'<pre style="background:#f8fafc;border:1px solid #e2e8f0;border-radius:8px;'
            f'padding:12px;font-size:0.75rem;overflow-x:auto;white-space:pre-wrap;">'
            f'{_escape(new_api)}</pre>'
        ) if new_api else ""
        notes_html = (
            f'<p style="font-size:0.85rem;color:#64748b;background:#f8fafc;border-left:3px solid #e2e8f0;'
            f'padding:8px 12px;border-radius:0 6px 6px 0;">{_escape(notes)}</p>'
        ) if notes else ""

        block_id = f"ticket-{tid}"
        blocks.append(f"""
<div class="suite-block" id="{block_id}">
  <div class="suite-header" onclick="toggleSuite('{block_id}')">
    <span class="suite-toggle" id="toggle-{block_id}">▶</span>
    <span style="font-weight:700;color:#334155;font-size:0.95rem;">#{tid}</span>
    <span style="font-weight:600;color:#1e293b;margin-left:4px;">{_escape(title)}</span>
    <span style="margin-left:auto;display:flex;align-items:center;gap:12px;">
      {tc_summary}
      {_ticket_status_badge(status)}
    </span>
  </div>
  <div class="suite-body" id="body-{block_id}" style="display:none;padding:20px 24px;">
    <p style="color:#475569;margin-bottom:16px;">{_escape(description)}</p>

    <div style="display:grid;grid-template-columns:1fr 1fr;gap:24px;margin-bottom:20px;">
      <div>
        <div style="font-size:0.75rem;font-weight:600;color:#94a3b8;text-transform:uppercase;
                    letter-spacing:.06em;margin-bottom:8px;">Acceptance Criteria</div>
        <ul style="list-style:none;padding:0;">{crit_html}</ul>
      </div>
      <div>
        <div style="font-size:0.75rem;font-weight:600;color:#94a3b8;text-transform:uppercase;
                    letter-spacing:.06em;margin-bottom:8px;">Affected Files</div>
        <ul style="list-style:none;padding:0;">{files_html}</ul>
        <div style="margin-top:12px;font-size:0.75rem;color:#94a3b8;">
          Created: {created} &nbsp;·&nbsp; Updated: {updated}
        </div>
      </div>
    </div>

    {"<div style='margin-bottom:20px;'><div style='font-size:0.75rem;font-weight:600;color:#94a3b8;text-transform:uppercase;letter-spacing:.06em;margin-bottom:8px;'>API / Interface</div>" + api_html + "</div>" if api_html else ""}

    <div style="margin-bottom:16px;">
      <div style="font-size:0.75rem;font-weight:600;color:#94a3b8;text-transform:uppercase;
                  letter-spacing:.06em;margin-bottom:8px;">
        Test Cases ({tc_total}) — {tc_passed} passing
      </div>
      <ul style="list-style:none;padding:0;columns:2;gap:24px;">{tc_html}</ul>
    </div>

    {notes_html}
  </div>
</div>""")

    return f"""
<div class="cards">{cards}</div>
<div style="display:flex;align-items:center;gap:12px;margin:32px 0 12px;">
  <h2 style="margin:0;border:none;padding:0;">Tickets</h2>
  <input id="bl-search" type="text" placeholder="Filter tickets…"
    oninput="filterBacklog()" style="margin-left:auto;" />
  <button onclick="expandAll()" class="btn-sm">Expand all</button>
  <button onclick="collapseAll()" class="btn-sm">Collapse all</button>
</div>
<div id="backlog-container">
{"".join(blocks)}
</div>
<script>
function filterBacklog() {{
  const q = document.getElementById('bl-search').value.toLowerCase();
  document.querySelectorAll('#backlog-container .suite-block').forEach(block => {{
    block.style.display = (!q || block.textContent.toLowerCase().includes(q)) ? '' : 'none';
  }});
}}
</script>
"""


# ---------------------------------------------------------------------------
# Section: Coverage tab
# ---------------------------------------------------------------------------

def _build_coverage_section(file_coverage: list[FileCoverage], cov_summary: dict) -> str:
    cov_pct = cov_summary.get("coverage_pct", 0.0)
    total_stmts = cov_summary.get("statement_count", 0)
    total_invoked = cov_summary.get("statements_invoked", 0)

    cards = "".join([
        _card("Total Coverage", f"{cov_pct}%", "#22c55e" if cov_pct >= 90 else "#f59e0b" if cov_pct >= 70 else "#ef4444"),
        _card("Statements covered", str(total_invoked), "#6366f1"),
        _card("Total statements", str(total_stmts), "#64748b"),
        _card("Files", str(len(file_coverage)), "#6366f1"),
    ])

    def cov_row(f: FileCoverage) -> str:
        row_bg = "" if f.pct >= 90 else 'style="background:#fff7ed;"' if f.pct >= 70 else 'style="background:#fef2f2;"'
        return (
            f"<tr {row_bg}>"
            f"<td><strong>{_escape(f.name)}</strong></td>"
            f"<td style='font-size:0.8rem;color:#6b7280;'>{_escape(f.package)}</td>"
            f"<td>{_cov_bar(f.pct)}</td>"
            f"<td style='text-align:right;color:#64748b;font-size:0.8rem;'>{f.stmt_invoked}/{f.stmt_count}</td>"
            f"</tr>"
        )

    cov_rows = "\n".join(cov_row(f) for f in sorted(file_coverage, key=lambda f: f.pct))

    return f"""
<div class="cards">{cards}</div>
<h2>Coverage by File</h2>
<table>
  <thead><tr><th>File</th><th>Package</th><th>Coverage</th><th>Statements</th></tr></thead>
  <tbody>{cov_rows}</tbody>
</table>
"""


# ---------------------------------------------------------------------------
# Full HTML page
# ---------------------------------------------------------------------------

def generate_html(
    cases: list[TestCase],
    file_coverage: list[FileCoverage],
    cov_summary: dict,
    plan: dict,
    backlog: dict,
) -> str:
    generated_at = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
    cov_pct = cov_summary.get("coverage_pct", 0.0)

    tc_section = _build_test_cases_section(cases, cov_pct)
    cov_section = _build_coverage_section(file_coverage, cov_summary)
    bl_section = _build_backlog_section(backlog, cases)

    ticket_count = len(backlog.get("tickets", []))

    return f"""<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Chess Game — Dashboard</title>
  <style>
    *, *::before, *::after {{ box-sizing: border-box; margin: 0; padding: 0; }}
    body {{ font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
            background: #f8fafc; color: #1e293b; line-height: 1.5; }}
    header {{ background: linear-gradient(135deg,#1e293b 0%,#334155 100%);
              color: #fff; padding: 32px 48px; }}
    header h1 {{ font-size: 1.6rem; font-weight: 700; }}
    header p  {{ color: #94a3b8; font-size: 0.9rem; margin-top: 4px; }}
    main {{ max-width: 1280px; margin: 0 auto; padding: 0 24px 32px; }}
    .cards {{ display: grid; grid-template-columns: repeat(auto-fit,minmax(160px,1fr));
              gap:16px; margin: 24px 0; }}
    h2 {{ font-size: 1.1rem; font-weight: 600; margin: 24px 0 12px; color: #334155;
          border-bottom: 2px solid #e2e8f0; padding-bottom: 8px; }}
    table {{ width: 100%; border-collapse: collapse; background: #fff;
             border-radius: 10px; overflow: hidden; box-shadow: 0 1px 4px rgba(0,0,0,.07); }}
    th {{ background: #f1f5f9; padding: 10px 14px; text-align: left;
          font-size: 0.8rem; font-weight: 600; color: #475569; text-transform: uppercase;
          letter-spacing: .04em; }}
    td {{ padding: 9px 14px; border-bottom: 1px solid #f1f5f9; vertical-align: top; }}
    tr:last-child td {{ border-bottom: none; }}
    tr:hover td {{ background: #f8fafc; }}

    /* Tabs */
    .tab-nav {{ display: flex; gap: 4px; padding: 20px 0 0; border-bottom: 2px solid #e2e8f0;
                margin-bottom: 0; }}
    .tab-btn {{ padding: 10px 24px; border: none; background: none; cursor: pointer;
                font-size: 0.95rem; font-weight: 500; color: #64748b; border-radius: 8px 8px 0 0;
                border-bottom: 2px solid transparent; margin-bottom: -2px; transition: all .15s; }}
    .tab-btn:hover {{ background: #f1f5f9; color: #1e293b; }}
    .tab-btn.active {{ color: #6366f1; border-bottom-color: #6366f1; background: #fff; font-weight: 600; }}
    .tab-panel {{ display: none; padding-top: 8px; }}
    .tab-panel.active {{ display: block; }}

    /* Suite / ticket blocks */
    .suite-block {{ margin-bottom: 8px; border: 1px solid #e2e8f0; border-radius: 10px;
                    overflow: hidden; background: #fff; }}
    .suite-header {{ display: flex; align-items: center; gap: 10px; padding: 12px 16px;
                     background: #f8fafc; cursor: pointer; user-select: none;
                     border-bottom: 1px solid #e2e8f0; transition: background .1s; }}
    .suite-header:hover {{ background: #f1f5f9; }}
    .suite-toggle {{ color: #94a3b8; font-size: 0.8rem; }}
    .suite-body table {{ border-radius: 0; box-shadow: none; }}

    /* Search + buttons */
    input[type="text"] {{ padding: 8px 14px; border: 1px solid #e2e8f0; border-radius: 8px;
                          font-size: 0.9rem; width: 280px; outline: none; }}
    input[type="text"]:focus {{ border-color: #6366f1; box-shadow: 0 0 0 3px rgba(99,102,241,.15); }}
    .btn-sm {{ padding: 7px 14px; border: 1px solid #e2e8f0; border-radius: 7px; background: #fff;
               font-size: 0.82rem; cursor: pointer; color: #475569; transition: all .1s; }}
    .btn-sm:hover {{ background: #f1f5f9; border-color: #cbd5e1; }}
    footer {{ text-align:center; padding: 24px; color:#94a3b8; font-size:0.8rem; }}
  </style>
</head>
<body>
<header>
  <h1>♟ Chess Game — Dashboard</h1>
  <p>Generated {generated_at} &nbsp;·&nbsp; TestAgent + CodeAgent</p>
</header>
<main>
  <div class="tab-nav">
    <button class="tab-btn active" onclick="switchTab('tests', this)">Test Cases</button>
    <button class="tab-btn" onclick="switchTab('backlog', this)">Backlog ({ticket_count})</button>
    <button class="tab-btn" onclick="switchTab('coverage', this)">Coverage</button>
  </div>

  <div id="tab-tests" class="tab-panel active">
    {tc_section}
  </div>
  <div id="tab-backlog" class="tab-panel">
    {bl_section}
  </div>
  <div id="tab-coverage" class="tab-panel">
    {cov_section}
  </div>
</main>
<footer>Generated by <strong>dashboard.py</strong> &nbsp;·&nbsp; chess-game project</footer>

<script>
function switchTab(name, btn) {{
  document.querySelectorAll('.tab-panel').forEach(p => p.classList.remove('active'));
  document.querySelectorAll('.tab-btn').forEach(b => b.classList.remove('active'));
  document.getElementById('tab-' + name).classList.add('active');
  btn.classList.add('active');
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

    backlog = load_backlog()
    print(f"  Backlog: {len(backlog.get('tickets', []))} tickets")

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    html = generate_html(cases, file_coverage, cov_summary, plan, backlog)
    out_file = OUT_DIR / "index.html"
    out_file.write_text(html, encoding="utf-8")
    print(f"\n[dashboard] ✅ Report written to {out_file.relative_to(PROJECT_ROOT)}")
    print(f"  Open with: xdg-open {out_file}  (or your browser)")


if __name__ == "__main__":
    main()
