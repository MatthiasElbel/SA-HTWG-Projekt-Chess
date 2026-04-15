"""
Chess AI — all bots powered by Stockfish with UCI_Elo limits.

Difficulty → Elo mapping:
  easy       1200   Rookie Ryan  (blunders regularly)
  medium     1500   Karen, Master Zheng
  chaos      1650   Chaos Carl   (Stockfish + aggressive move bias)
  hard       2400   Magnus       (near-GM level)
  stockfish  None   Prof. Boger  (full Stockfish 17, no limit)
"""

import chess
import chess.engine
import random
import pathlib
import shutil

# ── Stockfish binary ───────────────────────────────────────────────────────

def _stockfish_path() -> str | None:
    local = pathlib.Path(__file__).parent / "bin" / "stockfish"
    if local.exists():
        return str(local)
    return shutil.which("stockfish")


# ── Elo map ────────────────────────────────────────────────────────────────

_ELO: dict[str, int | None] = {
    "easy":       1320,   # Stockfish 17 minimum
    "medium":     1500,
    "chaos":      1650,
    "hard":       2400,
    "stockfish":  None,   # full strength — no UCI_LimitStrength
}


# ── Core engine call ───────────────────────────────────────────────────────

def _engine_move(
    board: chess.Board,
    elo: int | None,
    move_time: float = 1.5,
) -> chess.Move | None:
    """Run Stockfish and return the chosen Move object (or None on error)."""
    path = _stockfish_path()
    if path is None:
        print("[stockfish] binary not found", flush=True)
        return None
    try:
        with chess.engine.SimpleEngine.popen_uci(path) as engine:
            if elo is not None:
                engine.configure({"UCI_LimitStrength": True, "UCI_Elo": elo})
            result = engine.play(board, chess.engine.Limit(time=move_time))
            return result.move
    except Exception as e:
        print(f"[stockfish] ERROR: {e}", flush=True)
        return None


def _engine_multipv(
    board: chess.Board,
    elo: int | None,
    n: int = 5,
    move_time: float = 0.4,
) -> list[chess.Move]:
    """Return up to n candidate moves from Stockfish (MultiPV)."""
    path = _stockfish_path()
    if path is None:
        return list(board.legal_moves)[:n]
    try:
        with chess.engine.SimpleEngine.popen_uci(path) as engine:
            if elo is not None:
                engine.configure({"UCI_LimitStrength": True, "UCI_Elo": elo})
            infos = engine.analyse(
                board,
                chess.engine.Limit(time=move_time),
                multipv=n,
            )
            return [i["pv"][0] for i in infos if i.get("pv")]
    except Exception as e:
        print(f"[stockfish multipv] ERROR: {e}", flush=True)
        return list(board.legal_moves)[:n]


# ── Difficulty strategies ──────────────────────────────────────────────────

def _normal_move(board: chess.Board, elo: int | None) -> str | None:
    move = _engine_move(board, elo)
    if move:
        print(f"[stockfish] elo={elo} move={move.uci()}", flush=True)
    return move.uci() if move else None


def _chaos_move(board: chess.Board) -> str | None:
    """
    Chaos Carl: get top-5 Stockfish candidates, then heavily bias
    toward captures and checks — even at the cost of soundness.
    """
    elo = _ELO["chaos"]
    candidates = _engine_multipv(board, elo, n=5)
    if not candidates:
        return None

    captures = [m for m in candidates if board.is_capture(m)]
    checks   = [m for m in candidates if board.gives_check(m)]

    # Weight: captures×3, checks×2, rest×1
    pool = captures * 3 + checks * 2 + candidates
    move = random.choice(pool)
    print(f"[stockfish] chaos move={move.uci()}", flush=True)
    return move.uci()


# ── Public API ─────────────────────────────────────────────────────────────

def get_bot_move(fen: str, difficulty: str) -> str | None:
    board = chess.Board(fen)
    if not list(board.legal_moves):
        return None

    if difficulty == "chaos":
        return _chaos_move(board)

    elo = _ELO.get(difficulty)
    return _normal_move(board, elo)
