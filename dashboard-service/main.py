"""
Dashboard Microservice
======================
FastAPI service that serves the Chess Game test/coverage dashboard.

Endpoints:
  GET  /                      → full HTML dashboard (generated on-the-fly)
  GET  /api/data              → raw JSON payload
  POST /api/refresh           → rebuild target/dashboard/index.html + return summary
  GET  /health                → {"status": "ok", "tests": N, "coverage_pct": X}
  GET  /reports/gatling/      → latest Gatling HTML report
  GET  /reports/k6/{name}     → k6 JSON result (pretty-printed HTML)
  GET  /reports/jmh/{name}    → JMH JSON result (pretty-printed HTML)

Default port: 8093 (override with PORT env var)
"""

import json
import os
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent.parent))
from agents.dashboard import (
    parse_junit_xml,
    parse_scoverage_xml,
    parse_k6_db_results,
    parse_jmh_results,
    load_backlog,
    build_payload,
    generate_html,
    JMH_BASELINE,
    JMH_OPTIMIZED,
)

from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import HTMLResponse, RedirectResponse
from fastapi.staticfiles import StaticFiles
import uvicorn

app = FastAPI(title="Chess Dashboard Service", version="1.0.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)

APP_ROOT     = Path(__file__).parent          # /app  inside container
TARGET_DIR   = APP_ROOT / "target"
GATLING_DIR  = APP_ROOT / "gatling-results"   # volume-mounted

# ── Static files (Gatling HTML report) ───────────────────────────────────────

if GATLING_DIR.exists():
    app.mount("/reports/gatling/files", StaticFiles(directory=str(GATLING_DIR)), name="gatling")


# ── Helpers ───────────────────────────────────────────────────────────────────

def _json_report_html(title: str, path: Path) -> str:
    """Wrap a JSON file in a minimal dark-theme HTML page for browser viewing."""
    if not path.exists():
        raise HTTPException(status_code=404, detail=f"{path.name} not found")
    data = json.loads(path.read_text())
    pretty = json.dumps(data, indent=2, ensure_ascii=False)
    return f"""<!DOCTYPE html>
<html lang="de">
<head><meta charset="UTF-8">
<title>{title}</title>
<style>
  body{{background:#0d0b08;color:#d4cbb8;font-family:'Courier New',monospace;
        font-size:.82rem;line-height:1.6;padding:24px 32px;margin:0}}
  h1{{font-size:1rem;color:#c89a2a;margin-bottom:16px;font-family:sans-serif}}
  pre{{white-space:pre-wrap;word-break:break-all}}
  .back{{font-family:sans-serif;font-size:.78rem;color:#7a7260;
         text-decoration:none;margin-bottom:14px;display:inline-block}}
  .back:hover{{color:#c89a2a}}
</style>
</head>
<body>
<a href="/" class="back">‹ Zurück zum Dashboard</a>
<h1>{title}</h1>
<pre>{pretty}</pre>
</body></html>"""


def _build_payload() -> dict:
    cases                 = parse_junit_xml()
    file_cov, cov_summary = parse_scoverage_xml()
    backlog               = load_backlog()
    k6_db                 = parse_k6_db_results()
    jmh_baseline          = parse_jmh_results(JMH_BASELINE)
    jmh_optimized         = parse_jmh_results(JMH_OPTIMIZED)
    return build_payload(cases, file_cov, cov_summary, backlog,
                         k6_db=k6_db, jmh_baseline=jmh_baseline,
                         jmh_optimized=jmh_optimized)


# ── Dashboard ─────────────────────────────────────────────────────────────────

@app.get("/", response_class=HTMLResponse)
async def get_dashboard():
    return generate_html(_build_payload())


@app.get("/api/data")
async def get_data():
    return _build_payload()


@app.post("/api/refresh")
async def refresh():
    payload  = _build_payload()
    html     = generate_html(payload)
    out_file = APP_ROOT / "target" / "dashboard" / "index.html"
    out_file.parent.mkdir(parents=True, exist_ok=True)
    out_file.write_text(html, encoding="utf-8")
    return {
        "ok":          True,
        "generatedAt": payload["generatedAt"],
        "tests":       payload["tests"]["total"],
        "passed":      payload["tests"]["passed"],
        "failed":      payload["tests"]["failed"],
        "coveragePct": payload["coverage"]["adjPct"],
    }


@app.get("/health")
async def health():
    payload = _build_payload()
    return {
        "status":      "ok",
        "tests":       payload["tests"]["total"],
        "passed":      payload["tests"]["passed"],
        "failed":      payload["tests"]["failed"],
        "coveragePct": payload["coverage"]["adjPct"],
    }


# ── Report endpoints ──────────────────────────────────────────────────────────

def _latest_gatling_report(base: Path) -> str | None:
    """Return the URL path to the newest index.html under `base`, or None."""
    try:
        runs = sorted(
            (r for r in base.iterdir() if (r / "index.html").exists()),
            reverse=True
        )
        if runs:
            rel = runs[0].relative_to(GATLING_DIR)
            return f"/reports/gatling/files/{rel}/index.html"
    except OSError:
        pass
    return None


@app.get("/reports/gatling", response_class=RedirectResponse,
         responses={404: {"description": "No Gatling report found"}})
async def gatling_redirect():
    """Redirect to the latest Gatling simulation report (any DB)."""
    if not GATLING_DIR.exists():
        raise HTTPException(status_code=404, detail="Gatling results not mounted")
    # prefer per-DB subdirs first, then flat results
    for sub in ("slick", "mongo", "postgres"):
        url = _latest_gatling_report(GATLING_DIR / sub)
        if url:
            return RedirectResponse(url)
    url = _latest_gatling_report(GATLING_DIR)
    if url:
        return RedirectResponse(url)
    raise HTTPException(status_code=404, detail="No Gatling report — run 'make perf-gatling-all' first")


@app.get("/reports/gatling/{db}", response_class=RedirectResponse,
         responses={404: {"description": "No Gatling report for this DB"}})
async def gatling_db_redirect(db: str):
    """Redirect to the latest Gatling report for a specific DB backend."""
    if db not in ("slick", "mongo", "postgres"):
        raise HTTPException(status_code=404, detail=f"Unknown DB '{db}'")
    if not GATLING_DIR.exists():
        raise HTTPException(status_code=404, detail="Gatling results not mounted")
    url = _latest_gatling_report(GATLING_DIR / db)
    if url:
        return RedirectResponse(url)
    raise HTTPException(status_code=404, detail=f"No Gatling report for '{db}' — run 'make perf-gatling-all' first")


@app.get("/reports/k6/{name}", response_class=HTMLResponse,
         responses={404: {"description": "Unknown report name or result file not yet generated"}})
async def k6_report(name: str):
    """Pretty-print a k6 JSON result file."""
    safe = {
        "summary":  TARGET_DIR / "k6-summary.json",
        "slick":    TARGET_DIR / "k6-db-slick.json",
        "mongo":    TARGET_DIR / "k6-db-mongo.json",
        "postgres": TARGET_DIR / "k6-db-postgres.json",
    }
    if name not in safe:
        raise HTTPException(status_code=404, detail=f"Unknown report '{name}'")
    return _json_report_html(f"k6 — {name}", safe[name])


@app.get("/reports/jmh/{name}", response_class=HTMLResponse,
         responses={404: {"description": "Unknown report name or result file not yet generated"}})
async def jmh_report(name: str):
    """Pretty-print a JMH JSON result file."""
    safe = {
        "baseline":  JMH_BASELINE,
        "optimized": JMH_OPTIMIZED,
    }
    if name not in safe:
        raise HTTPException(status_code=404, detail=f"Unknown report '{name}'")
    return _json_report_html(f"JMH — {name}", safe[name])


if __name__ == "__main__":
    host = os.getenv("HOST", "0.0.0.0")
    port = int(os.getenv("PORT", 8093))
    print(f"Dashboard service running on http://{host}:{port}")
    uvicorn.run(app, host=host, port=port)
