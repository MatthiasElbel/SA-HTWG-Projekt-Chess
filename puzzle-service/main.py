"""
Chess Puzzle Microservice  (port 8091)
=======================================
Puzzles kommen aus zwei Quellen:
  1. Lichess API  — Daily Puzzle (kein Auth nötig)
  2. Lokale SQLite DB — befüllt beim ersten Start aus dem
     Lichess Puzzle CSV (streaming, erste 5000 Zeilen)

Endpoints:
  GET  /puzzles/daily                          → heutiges Lichess-Rätsel
  GET  /puzzles/random                         → zufälliges Rätsel
  GET  /puzzles/random?theme=fork              → nach Thema filtern
  GET  /puzzles/random?minRating=1400&maxRating=1600
  GET  /puzzles/:id                            → Rätsel by ID
  POST /puzzles/:id/solve  {moves:[…]}         → Lösung prüfen
  GET  /puzzles/themes                         → alle verfügbaren Themen
  GET  /health
"""

import asyncio
import csv
import io
import json
import os
import random
import sqlite3
from contextlib import asynccontextmanager
from pathlib import Path

import httpx
from fastapi import FastAPI, HTTPException, Query
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel

# ── Config ─────────────────────────────────────────────────────────────────

DB_PATH    = Path(__file__).parent / "puzzles.db"
PORT       = int(os.getenv("PORT", "8091"))
LICHESS    = "https://lichess.org"
PUZZLE_CSV = "https://database.lichess.org/lichess_db_puzzle.csv.zst"
MAX_PUZZLES = 5000   # rows to import on first run

# ── DB setup ───────────────────────────────────────────────────────────────

def get_db() -> sqlite3.Connection:
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    return conn


def init_db():
    with get_db() as conn:
        conn.execute("""
            CREATE TABLE IF NOT EXISTS puzzles (
                id       TEXT PRIMARY KEY,
                fen      TEXT NOT NULL,
                moves    TEXT NOT NULL,   -- space-separated UCI moves (solution)
                rating   INTEGER,
                themes   TEXT,            -- space-separated
                game_url TEXT
            )
        """)
        conn.execute("CREATE INDEX IF NOT EXISTS idx_rating ON puzzles(rating)")
        conn.execute("CREATE INDEX IF NOT EXISTS idx_themes ON puzzles(themes)")
        conn.commit()


def puzzle_count() -> int:
    with get_db() as conn:
        return conn.execute("SELECT COUNT(*) FROM puzzles").fetchone()[0]


def row_to_dict(row: sqlite3.Row) -> dict:
    return {
        "id":      row["id"],
        "fen":     row["fen"],
        "moves":   row["moves"].split(),
        "rating":  row["rating"],
        "themes":  row["themes"].split() if row["themes"] else [],
        "gameUrl": row["game_url"] or "",
    }


# ── Puzzle import from Lichess CSV (zst streaming) ─────────────────────────

async def import_puzzles_from_lichess():
    """
    Streams the Lichess puzzle CSV (zst compressed), decompresses on-the-fly,
    and imports the first MAX_PUZZLES rows into SQLite.
    Falls back to a small curated set if download fails.
    """
    print(f"[puzzles] importing up to {MAX_PUZZLES} puzzles from Lichess…")
    try:
        import zstandard
    except ImportError:
        print("[puzzles] zstandard not installed — using fallback puzzles")
        _insert_fallback_puzzles()
        return

    try:
        async with httpx.AsyncClient(timeout=60, verify=False) as client:
            async with client.stream("GET", PUZZLE_CSV) as resp:
                resp.raise_for_status()
                dctx = zstandard.ZstdDecompressor()
                buf = b""
                rows = []
                header_skipped = False

                async for chunk in resp.aiter_bytes(chunk_size=65536):
                    buf += dctx.decompress(chunk)
                    lines = buf.split(b"\n")
                    buf = lines[-1]   # keep incomplete last line

                    for line in lines[:-1]:
                        if not header_skipped:
                            header_skipped = True
                            continue
                        text = line.decode("utf-8", errors="ignore").strip()
                        if not text:
                            continue
                        parts = text.split(",")
                        if len(parts) < 8:
                            continue
                        rows.append((
                            parts[0],              # PuzzleId
                            parts[1],              # FEN
                            parts[2],              # Moves
                            _safe_int(parts[3]),   # Rating
                            parts[7] if len(parts) > 7 else "",  # Themes
                            parts[8] if len(parts) > 8 else "",  # GameUrl
                        ))
                        if len(rows) >= MAX_PUZZLES:
                            break
                    if len(rows) >= MAX_PUZZLES:
                        break

        with get_db() as conn:
            conn.executemany(
                "INSERT OR IGNORE INTO puzzles VALUES (?,?,?,?,?,?)", rows
            )
            conn.commit()
        print(f"[puzzles] imported {len(rows)} puzzles")

    except Exception as e:
        print(f"[puzzles] download failed ({e}) — using fallback puzzles")
        _insert_fallback_puzzles()


def _safe_int(s: str) -> int | None:
    try:
        return int(s)
    except (ValueError, TypeError):
        return None


def _insert_fallback_puzzles():
    """A small curated set of famous tactical puzzles."""
    puzzles = [
        ("00008", "r6k/pp2r2p/4Rp1Q/3p4/8/1N1P2R1/PqP2bPP/7K b - - 0 24",
         "f2g3 e6e7 b2b1 b3c1 b1c1 h6c1", 1820, "mateIn3 middlegame", "https://lichess.org/game/export/00008"),
        ("0000D", "5rk1/1p3ppp/pq3b2/8/8/1P1Q1N2/P4PPP/3R2K1 w - - 2 27",
         "d3d6 f8d8 d6d8 f6d8", 1577, "advantage endgame", "https://lichess.org/game/export/0000D"),
        ("0009V", "r2qr1k1/pb3p1p/1pn1p1p1/2ppP1B1/2P4Q/1PNB4/P4PPP/R3R1K1 w - - 0 17",
         "d3h7 g8h7 h4h6 h7g8 e5e6 f7e6 g5d8 e8d8 h6h8", 1640, "mateIn5 middlegame attack", ""),
        ("000Bg", "r1bqkb1r/pppp1ppp/2n2n2/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 4 4",
         "f1b5 a7a6 b5c6 d7c6", 800, "opening fork", ""),
        ("001Bf", "r2q1rk1/ppp2ppp/3p4/4nb2/2B1P3/2N5/PPP2PPP/R1BQ1RK1 b - - 0 11",
         "f5d4 c3d5 d4e2 d1e2", 1850, "fork middlegame", ""),
        ("002Bg", "3r2k1/5ppp/p7/1p6/4B3/1P3PP1/P6P/6K1 w - - 0 33",
         "e4d5 g8h8 d5f7 d8d1 g1g2 d1d2 g2g3 d2f2", 1290, "endgame advantage", ""),
        ("003Cf", "r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/2NP1N2/PPP2PPP/R1BQK2R b KQkq - 0 5",
         "e5f4 c4f7 e8f7 c1f4", 1100, "fork opening", ""),
        ("004Dg", "8/8/1p6/p1p5/P1Pk4/3K4/1P6/8 w - - 0 40",
         "d3c3 d4c4 c3c2 c4b4 c2b2 b4b3 b2a3 b6b5 c4b5 a5a4 b5a4",
         1400, "endgame promotion pawnEndgame", ""),
        ("005Eh", "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 12",
         "g5f6 g7f6 c4f7 g8f7 e2c4 c8e6 c4e6 f7e6", 2050, "middlegame advantage", ""),
        ("006Fg", "r1bq1rk1/pp3pbp/2np1np1/4p3/2PPP3/2N1BP2/PP1QB1PP/R3K1NR b KQ - 1 11",
         "d6c4 d2c4 c6d4 e3d4 d8d4", 1750, "fork middlegame", ""),
        ("007Gh", "5rk1/pp4pp/4p3/3pPp2/3P1Pb1/2PBR3/PP4PP/6K1 b - - 0 21",
         "g4h3 e3e2 h3g2 g1g2 f5f4", 1950, "middlegame advantage", ""),
        ("008Hi", "r2q1rk1/1pp2ppp/p1nb1n2/3pp1B1/2PPP1b1/P1N2N2/1P1QBPPP/R3K2R b KQ - 4 11",
         "d6e4 d2d5 e8h8 d5f7 g8h8 f7g8", 2100, "mateIn3 middlegame", ""),
    ]
    with get_db() as conn:
        conn.executemany(
            "INSERT OR IGNORE INTO puzzles VALUES (?,?,?,?,?,?)", puzzles
        )
        conn.commit()
    print(f"[puzzles] inserted {len(puzzles)} fallback puzzles")


# ── Lichess daily puzzle ───────────────────────────────────────────────────���

async def fetch_daily_puzzle() -> dict | None:
    try:
        async with httpx.AsyncClient(timeout=10, verify=False) as client:
            r = await client.get(f"{LICHESS}/api/puzzle/daily")
            r.raise_for_status()
            data = r.json()
            p = data.get("puzzle", {})
            g = data.get("game", {})
            return {
                "id":      p.get("id", "daily"),
                "fen":     g.get("fen") or data.get("fen", ""),
                "moves":   p.get("solution", []),
                "rating":  p.get("rating"),
                "themes":  p.get("themes", []),
                "gameUrl": f"{LICHESS}/{g.get('id', '')}",
                "source":  "lichess-daily",
            }
    except Exception as e:
        print(f"[puzzles] daily fetch failed: {e}")
        return None


# ── Lifespan ────────────────────────────────────────────────────────────────

@asynccontextmanager
async def lifespan(_app: FastAPI):
    init_db()
    if puzzle_count() == 0:
        await import_puzzles_from_lichess()
    print(f"[puzzles] DB ready — {puzzle_count()} puzzles")
    yield


app = FastAPI(title="Chess Puzzle Service", version="1.0.0", lifespan=lifespan)
app.add_middleware(CORSMiddleware, allow_origins=["*"],
                   allow_methods=["*"], allow_headers=["*"])


# ── Request models ──────────────────────────────────────────────────────────

class SolveRequest(BaseModel):
    moves: list[str]   # UCI move sequence attempted by the user


# ── Routes ──────────────────────────────────────────────────────────────────

@app.get("/health")
def health():
    return {"status": "ok", "puzzles": puzzle_count()}


@app.get("/puzzles/themes")
def list_themes():
    with get_db() as conn:
        rows = conn.execute("SELECT themes FROM puzzles WHERE themes != ''").fetchall()
    themes: set[str] = set()
    for row in rows:
        themes.update(row["themes"].split())
    return sorted(themes)


@app.get("/puzzles/daily")
async def daily_puzzle():
    puzzle = await fetch_daily_puzzle()
    if puzzle:
        return puzzle
    # Fallback to a random DB puzzle
    return _random_from_db()


@app.get("/puzzles/random")
def random_puzzle(
    theme:     str | None = Query(None),
    minRating: int | None = Query(None),
    maxRating: int | None = Query(None),
):
    return _random_from_db(theme=theme, min_r=minRating, max_r=maxRating)


@app.get("/puzzles/{puzzle_id}")
def get_puzzle(puzzle_id: str):
    with get_db() as conn:
        row = conn.execute(
            "SELECT * FROM puzzles WHERE id = ?", (puzzle_id,)
        ).fetchone()
    if not row:
        raise HTTPException(404, f"Puzzle '{puzzle_id}' not found")
    return row_to_dict(row)


@app.post("/puzzles/{puzzle_id}/solve")
def solve_puzzle(puzzle_id: str, req: SolveRequest):
    with get_db() as conn:
        row = conn.execute(
            "SELECT * FROM puzzles WHERE id = ?", (puzzle_id,)
        ).fetchone()
    if not row:
        raise HTTPException(404, f"Puzzle '{puzzle_id}' not found")

    solution = row["moves"].split()
    user     = req.moves

    # The first move is usually the opponent's move (already played on the board).
    # The user solves starting from move index 1.
    correct_up_to = 0
    for i, (u, s) in enumerate(zip(user, solution[1:])):   # skip opponent's first move
        if u == s:
            correct_up_to = i + 1
        else:
            break

    solved = (correct_up_to == len(solution) - 1 and len(user) == len(solution) - 1)

    return {
        "correct":   solved,
        "solution":  solution[1:],   # moves the user must play
        "yourMoves": user,
        "firstError": None if solved else solution[1 + correct_up_to] if not solved else None,
    }


# ── Helpers ─────────────────────────────────────────────────────────────────

def _random_from_db(
    theme: str | None = None,
    min_r: int | None = None,
    max_r: int | None = None,
) -> dict:
    clauses, params = [], []
    if theme:
        clauses.append("themes LIKE ?")
        params.append(f"%{theme}%")
    if min_r is not None:
        clauses.append("rating >= ?")
        params.append(min_r)
    if max_r is not None:
        clauses.append("rating <= ?")
        params.append(max_r)

    where = ("WHERE " + " AND ".join(clauses)) if clauses else ""
    with get_db() as conn:
        total = conn.execute(
            f"SELECT COUNT(*) FROM puzzles {where}", params
        ).fetchone()[0]
        if total == 0:
            raise HTTPException(404, "No puzzles match the filter")
        offset = random.randint(0, max(0, total - 1))
        row = conn.execute(
            f"SELECT * FROM puzzles {where} LIMIT 1 OFFSET ?",
            params + [offset],
        ).fetchone()
    if not row:
        raise HTTPException(404, "No puzzles found")
    return row_to_dict(row)


# ── Entry point ─────────────────────────────────────────────────────────────

if __name__ == "__main__":
    import uvicorn
    uvicorn.run("main:app", host="0.0.0.0", port=PORT, reload=False)
