#!/usr/bin/env python3
"""
Local ticket system — no GitHub, no API key needed.
Stores tickets in backlog.json and generates backlog.html.

Usage:
  python agents/backlog.py add   "PGN Export" "description..."
  python agents/backlog.py show  3
  python agents/backlog.py list
  python agents/backlog.py status 3 in-progress
  python agents/backlog.py html
"""

from __future__ import annotations

import json
import sys
from datetime import datetime
from pathlib import Path

ROOT     = Path(__file__).parent.parent
DB       = ROOT / "backlog.json"
HTML_OUT = ROOT / "target" / "backlog.html"

STATUSES = ["open", "in-progress", "tests-written", "done"]


# ── DB helpers ───────────────────────────────────────────────────────────────

def _load() -> dict:
    return json.loads(DB.read_text())

def _save(data: dict) -> None:
    DB.write_text(json.dumps(data, indent=2))


# ── Commands ─────────────────────────────────────────────────────────────────

def cmd_add(title: str, description: str = "") -> dict:
    data = _load()
    ticket = {
        "id":          data["next_id"],
        "title":       title,
        "description": description,
        "status":      "open",
        "created_at":  datetime.now().isoformat(timespec="seconds"),
        "updated_at":  datetime.now().isoformat(timespec="seconds"),
        "acceptance_criteria": [],
        "affected_files":      [],
        "test_cases":          [],
        "notes":               "",
    }
    data["tickets"].append(ticket)
    data["next_id"] += 1
    _save(data)
    print(f"Created ticket #{ticket['id']}: {title}")
    return ticket


def cmd_show(ticket_id: int) -> None:
    data = _load()
    t = next((t for t in data["tickets"] if t["id"] == ticket_id), None)
    if not t:
        print(f"Ticket #{ticket_id} not found")
        return
    print(json.dumps(t, indent=2))


def cmd_list() -> None:
    data = _load()
    if not data["tickets"]:
        print("No tickets yet.")
        return
    for t in data["tickets"]:
        print(f"#{t['id']:3}  [{t['status']:14}]  {t['title']}")


def cmd_status(ticket_id: int, status: str) -> None:
    if status not in STATUSES:
        print(f"Invalid status. Use: {', '.join(STATUSES)}")
        sys.exit(1)
    data = _load()
    t = next((t for t in data["tickets"] if t["id"] == ticket_id), None)
    if not t:
        print(f"Ticket #{ticket_id} not found")
        sys.exit(1)
    old = t["status"]
    t["status"]     = status
    t["updated_at"] = datetime.now().isoformat(timespec="seconds")
    _save(data)
    print(f"Ticket #{ticket_id}: {old} → {status}")


def cmd_update(ticket_id: int, field: str, value: str) -> None:
    """Update a field on a ticket (used by agents)."""
    data = _load()
    t = next((t for t in data["tickets"] if t["id"] == ticket_id), None)
    if not t:
        print(f"Ticket #{ticket_id} not found"); sys.exit(1)
    if field in ("acceptance_criteria", "affected_files", "test_cases"):
        t[field] = json.loads(value)
    else:
        t[field] = value
    t["updated_at"] = datetime.now().isoformat(timespec="seconds")
    _save(data)
    print(f"Ticket #{ticket_id}.{field} updated")


# ── HTML generation ───────────────────────────────────────────────────────────

STATUS_COLOR = {
    "open":          "#6366f1",
    "in-progress":   "#f59e0b",
    "tests-written": "#3b82f6",
    "done":          "#22c55e",
}

def cmd_html() -> None:
    data   = _load()
    tickets = data["tickets"]
    rows   = ""
    for t in reversed(tickets):
        color = STATUS_COLOR.get(t["status"], "#94a3b8")
        ac = "".join(f"<li>{c}</li>" for c in t.get("acceptance_criteria", []))
        ac_html = f"<ul style='margin:4px 0 0 16px;font-size:0.8rem;color:#475569;'>{ac}</ul>" if ac else ""
        tc_count = len(t.get("test_cases", []))
        tc_badge = (f'<span style="font-size:0.75rem;color:#6366f1;">🧪 {tc_count} tests</span>'
                    if tc_count else "")
        rows += f"""
        <tr>
          <td style="font-weight:600;color:#334155;">#{t['id']}</td>
          <td>
            <strong>{t['title']}</strong>
            {ac_html}
          </td>
          <td>
            <span style="background:{color};color:#fff;padding:2px 10px;
                         border-radius:99px;font-size:0.75rem;font-weight:600;">
              {t['status']}
            </span>
          </td>
          <td style="font-size:0.8rem;color:#64748b;">{tc_badge}</td>
          <td style="font-size:0.75rem;color:#94a3b8;">{t['created_at'][:10]}</td>
        </tr>"""

    summary = {s: sum(1 for t in tickets if t["status"] == s) for s in STATUSES}
    cards   = "".join(
        f'<div style="background:#fff;border-radius:10px;padding:16px 24px;'
        f'box-shadow:0 1px 3px rgba(0,0,0,.08);border-left:4px solid {STATUS_COLOR[s]};">'
        f'<div style="font-size:1.6rem;font-weight:700;color:{STATUS_COLOR[s]};">{summary[s]}</div>'
        f'<div style="color:#64748b;font-size:0.8rem;">{s}</div></div>'
        for s in STATUSES
    )

    html = f"""<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8"/>
  <title>Chess Game — Backlog</title>
  <style>
    body{{font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif;
         background:#f8fafc;color:#1e293b;margin:0;}}
    header{{background:linear-gradient(135deg,#1e293b,#334155);color:#fff;padding:28px 48px;}}
    header h1{{font-size:1.4rem;font-weight:700;}}
    header p{{color:#94a3b8;font-size:0.85rem;margin-top:4px;}}
    main{{max-width:960px;margin:0 auto;padding:28px 20px;}}
    .cards{{display:grid;grid-template-columns:repeat(4,1fr);gap:12px;margin-bottom:28px;}}
    table{{width:100%;border-collapse:collapse;background:#fff;border-radius:10px;
           overflow:hidden;box-shadow:0 1px 3px rgba(0,0,0,.07);}}
    th{{background:#f1f5f9;padding:10px 14px;text-align:left;font-size:0.75rem;
        font-weight:600;color:#475569;text-transform:uppercase;letter-spacing:.04em;}}
    td{{padding:10px 14px;border-bottom:1px solid #f1f5f9;vertical-align:top;}}
    tr:last-child td{{border-bottom:none;}}
    tr:hover td{{background:#f8fafc;}}
  </style>
</head>
<body>
<header>
  <h1>♟ Chess Game — Backlog</h1>
  <p>Last updated: {datetime.now().strftime('%Y-%m-%d %H:%M')}</p>
</header>
<main>
  <div class="cards">{cards}</div>
  <table>
    <thead><tr><th>#</th><th>Title</th><th>Status</th><th>Tests</th><th>Created</th></tr></thead>
    <tbody>{rows}</tbody>
  </table>
</main>
</body>
</html>"""

    HTML_OUT.parent.mkdir(parents=True, exist_ok=True)
    HTML_OUT.write_text(html)
    print(f"Backlog HTML written: target/backlog.html")


# ── Entry point ───────────────────────────────────────────────────────────────

if __name__ == "__main__":
    args = sys.argv[1:]
    if not args:
        cmd_list(); sys.exit(0)

    match args[0]:
        case "add":
            cmd_add(args[1], args[2] if len(args) > 2 else "")
        case "show":
            cmd_show(int(args[1]))
        case "list":
            cmd_list()
        case "status":
            cmd_status(int(args[1]), args[2])
        case "update":
            cmd_update(int(args[1]), args[2], args[3])
        case "html":
            cmd_html()
        case _:
            print(f"Unknown command: {args[0]}")
            sys.exit(1)
