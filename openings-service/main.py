"""
Chess Openings Microservice  (port 8092)
=========================================
Daten: lichess-org/chess-openings (MIT) — TSV-Dateien a–e
       werden beim ersten Start von GitHub geladen und in SQLite gecacht.

Endpoints:
  GET  /openings?fen=<epd>           → Eröffnungsname für eine Stellung
  GET  /openings?moves=e2e4+c7c5     → Eröffnungsname für Zugfolge (UCI)
  GET  /openings/search?q=sicilian   → Suche nach Name
  GET  /openings/eco/:code           → alle Varianten eines ECO-Codes
  GET  /openings/tree?fen=<epd>      → Fortsetzungen aus dieser Stellung
  GET  /health
"""

import os
import sqlite3
from contextlib import asynccontextmanager
from pathlib import Path

import chess
import httpx
from fastapi import FastAPI, HTTPException, Query
from fastapi.middleware.cors import CORSMiddleware

# ── Config ─────────────────────────────────────────────────────────────────

DB_PATH  = Path(__file__).parent / "openings.db"
PORT     = int(os.getenv("PORT", "8092"))
RAW_BASE = "https://raw.githubusercontent.com/lichess-org/chess-openings/master"
ECO_FILES = ["a", "b", "c", "d", "e"]



# ── PGN → UCI + EPD ─────────────────────────────────────────────────────────

def _pgn_to_uci_epd(pgn: str) -> tuple[str, str | None]:
    """
    Parse SAN move text like '1. e4 e5 2. Nf3' into UCI move list and EPD.
    Returns ("e2e4 e7e5 g1f3", "epd...") or ("", None) on failure.
    """
    import re
    board = chess.Board()
    uci_moves: list[str] = []
    sans = re.sub(r'\d+\.+\s*', '', pgn).split()
    try:
        for san in sans:
            san = san.strip()
            if not san:
                continue
            move = board.parse_san(san)
            uci_moves.append(move.uci())
            board.push(move)
        epd = " ".join(board.fen().split()[:4])
        return " ".join(uci_moves), epd
    except Exception:
        return "", None


# ── DB ──────────────────────────────────────────────────────────────────────

def get_db() -> sqlite3.Connection:
    conn = sqlite3.connect(DB_PATH)
    conn.row_factory = sqlite3.Row
    return conn


def init_db():
    with get_db() as conn:
        conn.execute("""
            CREATE TABLE IF NOT EXISTS openings (
                eco  TEXT NOT NULL,
                name TEXT NOT NULL,
                pgn  TEXT,
                uci  TEXT,
                epd  TEXT PRIMARY KEY   -- FEN without move counters
            )
        """)
        conn.execute("CREATE INDEX IF NOT EXISTS idx_eco  ON openings(eco)")
        conn.execute("CREATE INDEX IF NOT EXISTS idx_name ON openings(name)")
        conn.commit()


def opening_count() -> int:
    with get_db() as conn:
        return conn.execute("SELECT COUNT(*) FROM openings").fetchone()[0]


def row_to_dict(row: sqlite3.Row) -> dict:
    uci_moves = row["uci"].split() if row["uci"] else []
    return {
        "eco":   row["eco"],
        "name":  row["name"],
        "pgn":   row["pgn"] or "",
        "moves": uci_moves,
        "fen":   row["epd"],
    }


# ── Data import ─────────────────────────────────────────────────────────────

async def import_openings():
    print("[openings] downloading ECO data from GitHub…")
    rows = []
    async with httpx.AsyncClient(timeout=30, verify=False) as client:
        for letter in ECO_FILES:
            url = f"{RAW_BASE}/{letter}.tsv"
            try:
                r = await client.get(url)
                r.raise_for_status()
                lines = r.text.splitlines()
                # TSV has 3 columns: eco, name, pgn
                # We derive uci moves + epd via python-chess
                for line in lines[1:]:
                    parts = line.split("\t")
                    if len(parts) < 3:
                        continue
                    eco, name, pgn = parts[0].strip(), parts[1].strip(), parts[2].strip()
                    uci, epd = _pgn_to_uci_epd(pgn)
                    if epd:
                        rows.append((eco, name, pgn, uci, epd))
                print(f"[openings] {letter}.tsv → {len(lines)-1} entries")
            except Exception as e:
                print(f"[openings] failed to load {letter}.tsv: {e}")

    if not rows:
        print("[openings] all downloads failed — inserting fallback openings")
        _insert_fallback_openings()
        return

    with get_db() as conn:
        conn.executemany(
            "INSERT OR IGNORE INTO openings VALUES (?,?,?,?,?)", rows
        )
        conn.commit()
    print(f"[openings] total {opening_count()} openings imported")


def _insert_fallback_openings():
    """Most common openings as fallback."""
    rows = [
        ("B20","Sicilian Defense","1. e4 c5","e2e4 c7c5","rnbqkbnr/pp1ppppp/8/2p5/4P3/8/PPPP1PPP/RNBQKBNR w KQkq -"),
        ("C60","Ruy Lopez","1. e4 e5 2. Nf3 Nc6 3. Bb5","e2e4 e7e5 g1f3 b8c6 f1b5","r1bqkbnr/pppp1ppp/2n5/1B2p3/4P3/5N2/PPPP1PPP/RNBQK2R b KQkq -"),
        ("D06","Queen's Gambit","1. d4 d5 2. c4","d2d4 d7d5 c2c4","rnbqkbnr/ppp1pppp/8/3p4/2PP4/8/PP2PPPP/RNBQKBNR b KQkq -"),
        ("A45","Indian Defense","1. d4 Nf6","d2d4 g8f6","rnbqkb1r/pppppppp/5n2/8/3P4/8/PPP1PPPP/RNBQKBNR w KQkq -"),
        ("C00","French Defense","1. e4 e6","e2e4 e7e6","rnbqkbnr/pppp1ppp/4p3/8/4P3/8/PPPP1PPP/RNBQKBNR w KQkq -"),
        ("B10","Caro-Kann Defense","1. e4 c6","e2e4 c7c6","rnbqkbnr/pp1ppppp/2p5/8/4P3/8/PPPP1PPP/RNBQKBNR w KQkq -"),
        ("A00","Polish Opening","1. b4","b2b4","rnbqkbnr/pppppppp/8/8/1P6/8/P1PPPPPP/RNBQKBNR b KQkq -"),
        ("C20","King's Pawn Game","1. e4 e5","e2e4 e7e5","rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq -"),
        ("D00","Queen's Pawn Game","1. d4 d5","d2d4 d7d5","rnbqkbnr/ppp1pppp/8/3p4/3P4/8/PPP1PPPP/RNBQKBNR w KQkq -"),
        ("E00","Catalan Opening","1. d4 Nf6 2. c4 e6 3. g3","d2d4 g8f6 c2c4 e7e6 g2g3","rnbqkb1r/pppp1ppp/4pn2/8/2PP4/6P1/PP2PP1P/RNBQKBNR b KQkq -"),
        ("C50","Italian Game","1. e4 e5 2. Nf3 Nc6 3. Bc4","e2e4 e7e5 g1f3 b8c6 f1c4","r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R b KQkq -"),
        ("B00","King's Pawn Opening","1. e4","e2e4","rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq -"),
    ]
    with get_db() as conn:
        conn.executemany(
            "INSERT OR IGNORE INTO openings VALUES (?,?,?,?,?)", rows
        )
        conn.commit()
    print(f"[openings] {len(rows)} fallback openings inserted")


# ── FEN / EPD helpers ────────────────────────────────────────────────────────

def fen_to_epd(fen: str) -> str:
    """Strip move counters from FEN to get EPD (position key)."""
    return " ".join(fen.split()[:4])


def moves_to_epd(uci_moves: list[str]) -> str | None:
    """Play out UCI moves from starting position and return EPD."""
    board = chess.Board()
    try:
        for m in uci_moves:
            board.push_uci(m)
        return fen_to_epd(board.fen())
    except Exception:
        return None


# ── Lifespan ─────────────────────────────────────────────────────────────────

@asynccontextmanager
async def lifespan(_app: FastAPI):
    init_db()
    if opening_count() == 0:
        await import_openings()
    print(f"[openings] ready — {opening_count()} entries")
    yield


app = FastAPI(title="Chess Openings Service", version="1.0.0", lifespan=lifespan)
app.add_middleware(CORSMiddleware, allow_origins=["*"],
                   allow_methods=["*"], allow_headers=["*"])


# ── Routes ────────────────────────────────────────────────────────────────────

@app.get("/health")
def health():
    return {"status": "ok", "openings": opening_count()}


@app.get("/openings")
def lookup_opening(
    fen:   str | None = Query(None, description="FEN or EPD of the position"),
    moves: str | None = Query(None, description="Space-separated UCI moves, e.g. e2e4+c7c5"),
):
    if not fen and not moves:
        raise HTTPException(400, "Provide 'fen' or 'moves' query parameter")

    if moves:
        uci_list = moves.replace("+", " ").split()
        epd = moves_to_epd(uci_list)
        if not epd:
            raise HTTPException(422, "Invalid move sequence")
    else:
        epd = fen_to_epd(fen)

    # Exact match first
    with get_db() as conn:
        row = conn.execute(
            "SELECT * FROM openings WHERE epd = ?", (epd,)
        ).fetchone()

    if row:
        return row_to_dict(row)

    # Partial match — find the deepest known opening along the move path
    if moves:
        uci_list = moves.replace("+", " ").split()
        board = chess.Board()
        best: sqlite3.Row | None = None
        with get_db() as conn:
            for uci in uci_list:
                try:
                    board.push_uci(uci)
                except Exception:
                    break
                epd = fen_to_epd(board.fen())
                r = conn.execute(
                    "SELECT * FROM openings WHERE epd = ?", (epd,)
                ).fetchone()
                if r:
                    best = r
        if best:
            return {**row_to_dict(best), "partial": True}

    raise HTTPException(404, "Opening not found for this position")


@app.get("/openings/search")
def search_openings(q: str = Query(..., min_length=2)):
    with get_db() as conn:
        rows = conn.execute(
            "SELECT * FROM openings WHERE name LIKE ? ORDER BY eco LIMIT 30",
            (f"%{q}%",),
        ).fetchall()
    if not rows:
        raise HTTPException(404, f"No openings matching '{q}'")
    return [row_to_dict(r) for r in rows]


@app.get("/openings/eco/{code}")
def eco_openings(code: str):
    prefix = code.upper()
    with get_db() as conn:
        rows = conn.execute(
            "SELECT * FROM openings WHERE eco LIKE ? ORDER BY eco",
            (f"{prefix}%",),
        ).fetchall()
    if not rows:
        raise HTTPException(404, f"No openings for ECO '{code}'")
    return [row_to_dict(r) for r in rows]


@app.get("/openings/tree")
def opening_tree(fen: str = Query(...)):
    """All openings that START from (or pass through) the given position."""
    epd = fen_to_epd(fen)
    with get_db() as conn:
        rows = conn.execute(
            "SELECT * FROM openings WHERE uci LIKE ? OR epd = ? ORDER BY eco LIMIT 20",
            (f"% %",   epd),   # broad — refined below
        ).fetchall()

    # Filter: openings whose move prefix leads through this EPD
    result = []
    for row in rows:
        uci_moves = row["uci"].split() if row["uci"] else []
        board = chess.Board()
        for m in uci_moves:
            try:
                board.push_uci(m)
            except Exception:
                break
            if fen_to_epd(board.fen()) == epd:
                result.append(row_to_dict(row))
                break

    if not result:
        # Also return direct matches
        with get_db() as conn:
            rows2 = conn.execute(
                "SELECT * FROM openings WHERE epd = ?", (epd,)
            ).fetchall()
        result = [row_to_dict(r) for r in rows2]

    if not result:
        raise HTTPException(404, "No opening lines through this position")
    return result


# ── Entry point ───────────────────────────────────────────────────────────────

if __name__ == "__main__":
    import uvicorn
    uvicorn.run("main:app", host="0.0.0.0", port=PORT, reload=False)
