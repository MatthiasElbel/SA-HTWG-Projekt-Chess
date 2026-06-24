"""
Chess Spark Analytics Service — port 8094

GET /analytics?source=dummy  (default) — generated CSV data (pandas / Spark)
GET /analytics?source=real             — live Postgres game_records table

"engine" field distinguishes the computation backend:
  "spark"   → written by chess_batch_analytics.py
  "pandas"  → computed here from CSV
  "postgres"→ computed here from live DB
"""

import json
import os
import subprocess
from datetime import datetime
from pathlib import Path

import pandas as pd
import psycopg2
import psycopg2.extras
from fastapi import FastAPI, HTTPException, Query
from fastapi.middleware.cors import CORSMiddleware

# ── Config ────────────────────────────────────────────────────────────────────

SPARK_DIR      = Path(os.getenv("SPARK_DATA_DIR", "../spark"))
DATA_DIR       = SPARK_DIR / "data"
ANALYTICS_JSON = DATA_DIR / "analytics.json"
GAMES_CSV      = DATA_DIR / "chess_games.csv"
MOVES_CSV      = DATA_DIR / "chess_moves.csv"

POSTGRES_URL   = os.getenv("POSTGRES_URL", "postgresql://chess:chess@postgres:5432/chess")

# ── App ───────────────────────────────────────────────────────────────────────

app = FastAPI(title="Chess Spark Analytics Service", version="1.0.0")
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["GET", "POST", "OPTIONS"],
    allow_headers=["*"],
)

# ── Dummy data (pandas / Spark CSV) ──────────────────────────────────────────


def _compute_with_pandas() -> dict:
    games = pd.read_csv(GAMES_CSV)
    moves = pd.read_csv(MOVES_CSV)

    total_games = len(games)
    total_moves = len(moves)

    vc = games.groupby("winner").size().reset_index(name="count")
    vc["pct"] = (vc["count"] / total_games * 100).round(1)
    victory_distribution = vc.sort_values("count", ascending=False).to_dict("records")

    game_length = {
        "avg_plies": round(float(games["total_plies"].mean()), 1),
        "min_plies": int(games["total_plies"].min()),
        "max_plies": int(games["total_plies"].max()),
        "stddev":    round(float(games["total_plies"].std()), 1),
    }

    ww = games[games["winner"] == "White"].groupby("player_white").size()
    bw = games[games["winner"] == "Black"].groupby("player_black").size()
    gw = games.groupby("player_white").size()
    gb = games.groupby("player_black").size()
    leaderboard = []
    for p in sorted(set(games["player_white"]) | set(games["player_black"])):
        tw = int(ww.get(p, 0)) + int(bw.get(p, 0))
        tg = int(gw.get(p, 0)) + int(gb.get(p, 0))
        leaderboard.append({
            "player": p, "total_wins": tw,
            "white_wins": int(ww.get(p, 0)), "black_wins": int(bw.get(p, 0)),
            "total_games": tg,
            "win_rate": round(tw / tg * 100, 1) if tg else 0.0,
        })
    leaderboard.sort(key=lambda x: (-x["total_wins"], -x["win_rate"]))

    tmp = games.copy()
    tmp["abs_balance"] = tmp["final_balance"].abs()
    bal = (tmp.groupby("winner").agg(
        avg_balance    =("final_balance", lambda x: round(float(x.mean()), 2)),
        avg_abs_balance=("abs_balance",   lambda x: round(float(x.mean()), 2)),
        max_decisive   =("abs_balance",   "max"),
    ).reset_index().sort_values("winner"))
    bal["max_decisive"] = bal["max_decisive"].astype(int)
    balance_by_outcome = bal.to_dict("records")

    top = (games.assign(decisiveness=games["final_balance"].abs())
           .sort_values("decisiveness", ascending=False).head(5)
           [["game_id", "player_white", "player_black", "winner", "total_plies", "decisiveness"]])
    top_decisive = []
    for r in top.to_dict("records"):
        r["decisiveness"] = int(r["decisiveness"])
        r["total_plies"]  = int(r["total_plies"])
        top_decisive.append(r)

    cf = (games.groupby("winner").agg(
        avg_checks  =("checks", lambda x: round(float(x.mean()), 2)),
        max_checks  =("checks", "max"),
        total_checks=("checks", "sum"),
    ).reset_index().sort_values("avg_checks", ascending=False))
    cf["max_checks"]   = cf["max_checks"].astype(int)
    cf["total_checks"] = cf["total_checks"].astype(int)
    check_frequency = cf.to_dict("records")

    evo = (moves[moves["ply"] <= 30].groupby("ply").agg(
        avg_balance=("balance", lambda x: round(float(x.mean()), 2)),
        sample_size=("balance", "count"),
    ).reset_index().sort_values("ply"))
    evo["ply"]         = evo["ply"].astype(int)
    evo["sample_size"] = evo["sample_size"].astype(int)
    balance_evolution = evo.to_dict("records")

    return {
        "generated_at": datetime.now().isoformat(),
        "engine": "pandas", "source": "dummy",
        "total_games": total_games, "total_moves": total_moves,
        "victory_distribution": victory_distribution,
        "game_length": game_length,
        "leaderboard": leaderboard,
        "balance_by_outcome": balance_by_outcome,
        "top_decisive_games": top_decisive,
        "check_frequency": check_frequency,
        "balance_evolution": balance_evolution,
    }


def _load_or_compute() -> dict:
    if ANALYTICS_JSON.exists():
        return json.load(open(ANALYTICS_JSON))
    return _refresh_dummy()


def _refresh_dummy() -> dict:
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    subprocess.run(
        ["python3", str(SPARK_DIR / "generate_data.py")],
        cwd=str(SPARK_DIR), check=True, capture_output=True,
    )
    data = _compute_with_pandas()
    json.dump(data, open(ANALYTICS_JSON, "w"), indent=2)
    return data


# ── Real data (Postgres game_records) ────────────────────────────────────────

_EMPTY_REAL = {
    "generated_at": "",
    "engine": "postgres", "source": "real",
    "total_games": 0, "total_moves": 0,
    "victory_distribution": [],
    "game_length": {"avg_plies": 0, "min_plies": 0, "max_plies": 0, "stddev": 0},
    "leaderboard": [],
    "balance_by_outcome": [],
    "top_decisive_games": [],
    "check_frequency": [],
    "balance_evolution": [],
    "note": "Noch keine abgeschlossenen Partien in der Datenbank."
              " Spiele eine Partie im Web-UI und drücke 'Speichern'.",
}


def _winner_from(status: str, total_plies: int) -> str:
    """Derive winner from game status + move count.

    Odd total_plies → White made the last move → caused Checkmate → White wins.
    Even total_plies → Black made the last move → White wins if Black is in checkmate.
    """
    if status == "Checkmate":
        return "White" if total_plies % 2 == 1 else "Black"
    if status == "Stalemate":
        return "Stalemate"
    if status == "Draw":
        return "Draw"
    return "InProgress"


def _compute_real_analytics() -> dict:
    """Read from Postgres game_records and compute analytics."""
    conn = psycopg2.connect(POSTGRES_URL)
    try:
        with conn.cursor(cursor_factory=psycopg2.extras.RealDictCursor) as cur:
            cur.execute(
                "SELECT id, moves, status, created_at FROM game_records ORDER BY created_at DESC"
            )
            rows = cur.fetchall()
    finally:
        conn.close()

    if not rows:
        return {**_EMPTY_REAL, "generated_at": datetime.now().isoformat()}

    records = []
    for row in rows:
        moves_str  = row["moves"] or ""
        move_list  = [m for m in moves_str.split(",") if m]
        total_plies = len(move_list)
        status     = row["status"]
        records.append({
            "game_id":     row["id"][:8],
            "winner":      _winner_from(status, total_plies),
            "status":      status,
            "total_plies": total_plies,
        })

    df       = pd.DataFrame(records)
    finished = df[~df["winner"].isin(["InProgress"])]

    total_games = len(df)
    total_moves = int(df["total_plies"].sum())

    # 1. Victory distribution (finished games only)
    if len(finished):
        vc = finished.groupby("winner").size().reset_index(name="count")
        vc["pct"] = (vc["count"] / len(finished) * 100).round(1)
        victory_distribution = vc.sort_values("count", ascending=False).to_dict("records")
    else:
        victory_distribution = []

    # 2. Game length (all games)
    game_length = {
        "avg_plies": round(float(df["total_plies"].mean()), 1),
        "min_plies": int(df["total_plies"].min()),
        "max_plies": int(df["total_plies"].max()),
        "stddev":    round(float(df["total_plies"].std()), 1) if len(df) > 1 else 0.0,
    }

    # 3. Top 5 longest games (proxy for "most decisive" — no balance in DB)
    top = (df.sort_values("total_plies", ascending=False).head(5)
             [["game_id", "winner", "status", "total_plies"]]
             .to_dict("records"))
    for r in top:
        r["total_plies"] = int(r["total_plies"])

    return {
        "generated_at": datetime.now().isoformat(),
        "engine": "postgres", "source": "real",
        "total_games": total_games, "total_moves": total_moves,
        "victory_distribution": victory_distribution,
        "game_length": game_length,
        "leaderboard": [],           # no player names stored in DB
        "balance_by_outcome": [],    # no per-game balance in DB
        "top_decisive_games": top,   # longest games (total_plies)
        "check_frequency": [],       # not stored in DB
        "balance_evolution": [],     # not stored per-game in DB
    }


# ── Endpoints ─────────────────────────────────────────────────────────────────


@app.get("/health")
def health():
    info: dict = {"status": "ok", "has_data": ANALYTICS_JSON.exists()}
    if ANALYTICS_JSON.exists():
        try:
            d = json.load(open(ANALYTICS_JSON))
            info["last_updated"] = d.get("generated_at")
            info["total_games"]  = d.get("total_games")
            info["engine"]       = d.get("engine", "unknown")
        except Exception:
            pass
    return info


@app.get("/analytics")
def get_analytics(source: str = Query("dummy")):
    try:
        if source == "real":
            return _compute_real_analytics()
        return _load_or_compute()
    except Exception as exc:
        raise HTTPException(status_code=500, detail=str(exc))


@app.post("/analytics/refresh")
def refresh_analytics(source: str = Query("dummy")):
    try:
        if source == "real":
            data = _compute_real_analytics()
        else:
            data = _refresh_dummy()
        return {
            "message":      "refreshed",
            "engine":       data["engine"],
            "total_games":  data["total_games"],
            "generated_at": data["generated_at"],
        }
    except Exception as exc:
        raise HTTPException(status_code=500, detail=str(exc))
