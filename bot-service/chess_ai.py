"""
Chess AI — self-coded Minimax engine v2  (no external chess engines)

Improvements over v1:
  • Transposition table (Zobrist hashing)  — reuse already-computed positions
  • Iterative deepening + time control       — go deeper within the time budget
  • TT best-move-first ordering              — dramatically improves alpha-beta cuts
  • Killer moves heuristic                  — better quiet-move ordering
  • Null move pruning (R=3)                 — prune losing branches early
  • Check extensions (+1 ply when in check) — never miss tactical sequences
  • Better evaluation:
      - Endgame king table (king centralises late)
      - Pawn structure (doubled/isolated penalty, passed pawn bonus)
      - Bishop pair bonus
      - Rooks on open/semi-open files
  • Quiescence search retained              — no horizon effect

Difficulty → (time limit, max depth):
  easy      0.15 s  depth 2  + random among top-3
  medium    1.0  s  depth 6
  chaos     0.4  s  depth 3  + aggression bias
  hard      2.5  s  depth 8
  advanced  5.0  s  depth 10
"""

import chess
import random
import time
from typing import Optional

# ── Constants ──────────────────────────────────────────────────────────────

PIECE_VALUES: dict[int, int] = {
    chess.PAWN:   100,
    chess.KNIGHT: 320,
    chess.BISHOP: 330,
    chess.ROOK:   500,
    chess.QUEEN:  900,
    chess.KING:   20_000,
}

_INF  = 99_000
_MATE = 98_000   # score >= _MATE means a checkmate is on the board

# ── Piece-square tables (written rank-8 first, White's view) ──────────────

_PST_PAWN = [
     0,  0,  0,  0,  0,  0,  0,  0,
    50, 50, 50, 50, 50, 50, 50, 50,
    10, 10, 20, 30, 30, 20, 10, 10,
     5,  5, 10, 25, 25, 10,  5,  5,
     0,  0,  0, 20, 20,  0,  0,  0,
     5, -5,-10,  0,  0,-10, -5,  5,
     5, 10, 10,-20,-20, 10, 10,  5,
     0,  0,  0,  0,  0,  0,  0,  0,
]
_PST_KNIGHT = [
    -50,-40,-30,-30,-30,-30,-40,-50,
    -40,-20,  0,  0,  0,  0,-20,-40,
    -30,  0, 10, 15, 15, 10,  0,-30,
    -30,  5, 15, 20, 20, 15,  5,-30,
    -30,  0, 15, 20, 20, 15,  0,-30,
    -30,  5, 10, 15, 15, 10,  5,-30,
    -40,-20,  0,  5,  5,  0,-20,-40,
    -50,-40,-30,-30,-30,-30,-40,-50,
]
_PST_BISHOP = [
    -20,-10,-10,-10,-10,-10,-10,-20,
    -10,  0,  0,  0,  0,  0,  0,-10,
    -10,  0,  5, 10, 10,  5,  0,-10,
    -10,  5,  5, 10, 10,  5,  5,-10,
    -10,  0, 10, 10, 10, 10,  0,-10,
    -10, 10, 10, 10, 10, 10, 10,-10,
    -10,  5,  0,  0,  0,  0,  5,-10,
    -20,-10,-10,-10,-10,-10,-10,-20,
]
_PST_ROOK = [
     0,  0,  0,  0,  0,  0,  0,  0,
     5, 10, 10, 10, 10, 10, 10,  5,
    -5,  0,  0,  0,  0,  0,  0, -5,
    -5,  0,  0,  0,  0,  0,  0, -5,
    -5,  0,  0,  0,  0,  0,  0, -5,
    -5,  0,  0,  0,  0,  0,  0, -5,
    -5,  0,  0,  0,  0,  0,  0, -5,
     0,  0,  0,  5,  5,  0,  0,  0,
]
_PST_QUEEN = [
    -20,-10,-10, -5, -5,-10,-10,-20,
    -10,  0,  0,  0,  0,  0,  0,-10,
    -10,  0,  5,  5,  5,  5,  0,-10,
     -5,  0,  5,  5,  5,  5,  0, -5,
      0,  0,  5,  5,  5,  5,  0, -5,
    -10,  5,  5,  5,  5,  5,  0,-10,
    -10,  0,  5,  0,  0,  0,  0,-10,
    -20,-10,-10, -5, -5,-10,-10,-20,
]
_PST_KING_MG = [           # middlegame: castle and hide
    -30,-40,-40,-50,-50,-40,-40,-30,
    -30,-40,-40,-50,-50,-40,-40,-30,
    -30,-40,-40,-50,-50,-40,-40,-30,
    -30,-40,-40,-50,-50,-40,-40,-30,
    -20,-30,-30,-40,-40,-30,-30,-20,
    -10,-20,-20,-20,-20,-20,-20,-10,
     20, 20,  0,  0,  0,  0, 20, 20,
     20, 30, 10,  0,  0, 10, 30, 20,
]
_PST_KING_EG = [           # endgame: centralise
    -50,-40,-30,-20,-20,-30,-40,-50,
    -30,-20,-10,  0,  0,-10,-20,-30,
    -30,-10, 20, 30, 30, 20,-10,-30,
    -30,-10, 30, 40, 40, 30,-10,-30,
    -30,-10, 30, 40, 40, 30,-10,-30,
    -30,-10, 20, 30, 30, 20,-10,-30,
    -30,-30,  0,  0,  0,  0,-30,-30,
    -50,-30,-30,-30,-30,-30,-30,-50,
]
_PST: dict[int, list[int]] = {
    chess.PAWN:   _PST_PAWN,
    chess.KNIGHT: _PST_KNIGHT,
    chess.BISHOP: _PST_BISHOP,
    chess.ROOK:   _PST_ROOK,
    chess.QUEEN:  _PST_QUEEN,
    chess.KING:   _PST_KING_MG,
}


def _pst_idx(sq: int, is_white: bool) -> int:
    rank, file = sq >> 3, sq & 7
    return ((7 - rank) * 8 + file) if is_white else (rank * 8 + file)


# ── Transposition Table ────────────────────────────────────────────────────

_TT_EXACT = 0
_TT_LOWER = 1   # fail-high (alpha raised, returned >= beta)
_TT_UPPER = 2   # fail-low  (no move improved alpha)
_TT_MAX   = 800_000

# Each entry: (depth, score, flag, best_move | None)
_tt: dict[int, tuple[int, int, int, Optional[chess.Move]]] = {}


def _tt_probe(
    key: int, depth: int, alpha: int, beta: int
) -> Optional[int]:
    entry = _tt.get(key)
    if entry is None:
        return None
    e_depth, e_score, e_flag, _ = entry
    if e_depth < depth:
        return None
    if e_flag == _TT_EXACT:
        return e_score
    if e_flag == _TT_LOWER and e_score >= beta:
        return e_score
    if e_flag == _TT_UPPER and e_score <= alpha:
        return e_score
    return None


def _tt_store(
    key: int, depth: int, score: int, flag: int,
    best: Optional[chess.Move]
) -> None:
    if len(_tt) >= _TT_MAX:
        _tt.clear()
    existing = _tt.get(key)
    if existing is None or existing[0] <= depth:
        _tt[key] = (depth, score, flag, best)


def _tt_best(key: int) -> Optional[chess.Move]:
    entry = _tt.get(key)
    return entry[3] if entry else None


# ── Killer moves ───────────────────────────────────────────────────────────

_MAX_PLY   = 32
_killers: list[list[Optional[chess.Move]]] = [[None, None] for _ in range(_MAX_PLY)]


def _store_killer(ply: int, move: chess.Move) -> None:
    if ply < _MAX_PLY and move != _killers[ply][0]:
        _killers[ply][1] = _killers[ply][0]
        _killers[ply][0] = move


# ── Time control ───────────────────────────────────────────────────────────

_deadline: float = 0.0


class _TimeUp(Exception):
    pass


def _check_time() -> None:
    if time.monotonic() > _deadline:
        raise _TimeUp()


# ── Evaluation ─────────────────────────────────────────────────────────────

def _is_endgame(board: chess.Board) -> bool:
    majors = (
        len(board.pieces(chess.QUEEN,  chess.WHITE)) +
        len(board.pieces(chess.QUEEN,  chess.BLACK)) +
        len(board.pieces(chess.ROOK,   chess.WHITE)) +
        len(board.pieces(chess.ROOK,   chess.BLACK))
    )
    return majors <= 2


def _is_doubled(file: int, pawn_files: list[int]) -> bool:
    return pawn_files.count(file) > 1


def _is_isolated(file: int, pawn_files: list[int]) -> bool:
    return not any(abs(file - g) == 1 for g in pawn_files)


def _is_passed(sq: int, color: bool, opp_sqs: list[int]) -> bool:
    """True when no enemy pawn can block or capture this pawn's path."""
    f, r = sq & 7, sq >> 3
    for opp_sq in opp_sqs:
        of, or_ = opp_sq & 7, opp_sq >> 3
        if abs(f - of) > 1:
            continue
        if color == chess.WHITE and or_ > r:
            return False
        if color == chess.BLACK and or_ < r:
            return False
    return True


def _pawn_score_for(
    our_sqs: list[int],
    opp_sqs: list[int],
    color: bool,
) -> int:
    """Pawn structure score (positive = good for this color)."""
    our_files = [s & 7 for s in our_sqs]
    score = 0
    for sq in our_sqs:
        f, r = sq & 7, sq >> 3
        if _is_doubled(f, our_files):
            score -= 20
        if _is_isolated(f, our_files):
            score -= 15
        if _is_passed(sq, color, opp_sqs):
            advance = r if color == chess.WHITE else (7 - r)
            score += 20 + advance * 10
    return score


def _pawn_structure(board: chess.Board) -> int:
    """Pawn structure evaluation from White's perspective."""
    w_sqs = list(board.pieces(chess.PAWN, chess.WHITE))
    b_sqs = list(board.pieces(chess.PAWN, chess.BLACK))
    return (
        _pawn_score_for(w_sqs, b_sqs, chess.WHITE) -
        _pawn_score_for(b_sqs, w_sqs, chess.BLACK)
    )


def _extra_bonuses(board: chess.Board) -> int:
    score = 0
    # Bishop pair
    if len(board.pieces(chess.BISHOP, chess.WHITE)) >= 2:
        score += 30
    if len(board.pieces(chess.BISHOP, chess.BLACK)) >= 2:
        score -= 30
    # Rooks on open / semi-open files
    wp = {s & 7 for s in board.pieces(chess.PAWN, chess.WHITE)}
    bp = {s & 7 for s in board.pieces(chess.PAWN, chess.BLACK)}
    for sq in board.pieces(chess.ROOK, chess.WHITE):
        f = sq & 7
        if f not in wp and f not in bp:
            score += 20
        elif f not in wp:
            score += 10
    for sq in board.pieces(chess.ROOK, chess.BLACK):
        f = sq & 7
        if f not in bp and f not in wp:
            score -= 20
        elif f not in bp:
            score -= 10
    return score


def _evaluate(board: chess.Board) -> int:
    """Static evaluation from the current player's perspective."""
    if board.is_checkmate():
        return -_MATE
    if board.is_stalemate() or board.is_insufficient_material():
        return 0

    eg = _is_endgame(board)
    score = 0
    for sq in chess.SQUARES:
        piece = board.piece_at(sq)
        if piece is None:
            continue
        is_w = piece.color == chess.WHITE
        pt   = piece.piece_type
        pst  = (_PST_KING_EG if (pt == chess.KING and eg) else _PST[pt])
        v    = PIECE_VALUES[pt] + pst[_pst_idx(sq, is_w)]
        score += v if is_w else -v

    score += _pawn_structure(board)
    score += _extra_bonuses(board)
    return score if board.turn == chess.WHITE else -score


# ── Move ordering ──────────────────────────────────────────────────────────

def _move_priority(
    board: chess.Board,
    move: chess.Move,
    tt_best: Optional[chess.Move],
    ply: int,
) -> int:
    if move == tt_best:
        return 100_000                        # TT best move first
    s = 0
    if board.is_capture(move):
        victim   = board.piece_at(move.to_square)
        attacker = board.piece_at(move.from_square)
        if victim and attacker:
            # [CLOSURE] MVV-LVA: big victim, small attacker
            s += 10 * PIECE_VALUES[victim.piece_type] - PIECE_VALUES[attacker.piece_type]
        s += 5_000                            # captures always before quiet moves
    if move.promotion:
        s += PIECE_VALUES.get(move.promotion, 0) + 3_000
    if ply < _MAX_PLY:
        if move == _killers[ply][0]:
            s += 2_000
        elif move == _killers[ply][1]:
            s += 1_900
    if board.gives_check(move):
        s += 300
    return s


def _ordered_moves(
    board: chess.Board, tt_best: Optional[chess.Move] = None, ply: int = 0
) -> list[chess.Move]:
    moves = list(board.legal_moves)
    moves.sort(key=lambda m: _move_priority(board, m, tt_best, ply), reverse=True)
    return moves


# ── Quiescence search ──────────────────────────────────────────────────────

_QUIESCE_MAX = 5


def _quiescence(board: chess.Board, alpha: int, beta: int, depth: int = 0) -> int:
    stand_pat = _evaluate(board)
    if stand_pat >= beta:
        return beta
    if stand_pat > alpha:
        alpha = stand_pat
    if depth >= _QUIESCE_MAX:
        return alpha

    for move in _ordered_moves(board):
        if not board.is_capture(move) and not move.promotion:
            continue
        board.push(move)
        score = -_quiescence(board, -beta, -alpha, depth + 1)
        board.pop()
        if score >= beta:
            return beta
        if score > alpha:
            alpha = score
    return alpha


# ── Negamax helpers ────────────────────────────────────────────────────────

def _null_move_score(
    board: chess.Board, depth: int, beta: int, ply: int
) -> Optional[int]:
    """Try null-move pruning. Returns beta if a cutoff is triggered, else None."""
    if board.is_check() or depth < 4 or _is_endgame(board):
        return None
    board.push(chess.Move.null())
    try:
        score = -_negamax(board, depth - 3, -beta, -(beta - 1), ply + 1, null_ok=False)
    finally:
        board.pop()
    return beta if score >= beta else None


def _pvs_score(
    board: chess.Board,
    move: chess.Move,
    depth: int,
    alpha: int,
    beta: int,
    ply: int,
    is_first: bool,
) -> int:
    """Search one move using PVS (full window for first, null window for rest)."""
    board.push(move)
    try:
        if is_first:
            return -_negamax(board, depth - 1, -beta, -alpha, ply + 1)
        score = -_negamax(board, depth - 1, -(alpha + 1), -alpha, ply + 1)
        if alpha < score < beta:
            score = -_negamax(board, depth - 1, -beta, -score, ply + 1)
        return score
    finally:
        board.pop()


def _beta_cutoff(
    board: chess.Board,
    move: chess.Move,
    key: int,
    depth: int,
    beta: int,
    ply: int,
) -> int:
    """Record killer + TT entry on a beta cutoff and return beta."""
    if not board.is_capture(move):
        _store_killer(ply, move)
    _tt_store(key, depth, beta, _TT_LOWER, move)
    return beta


# ── Negamax with Alpha-Beta, TT, null-move, killers, PVS ──────────────────

def _negamax(
    board: chess.Board,
    depth: int,
    alpha: int,
    beta: int,
    ply: int = 0,
    null_ok: bool = True,
) -> int:
    _check_time()

    key      = board.zobrist_hash()
    tt_score = _tt_probe(key, depth, alpha, beta)
    if tt_score is not None:
        return tt_score

    if board.is_checkmate():
        return -(_MATE + depth)
    if board.is_stalemate() or board.is_insufficient_material() or board.can_claim_draw():
        return 0
    if depth == 0:
        return _quiescence(board, alpha, beta)

    if board.is_check():
        depth += 1   # check extension

    if null_ok:
        cutoff = _null_move_score(board, depth, beta, ply)
        if cutoff is not None:
            return cutoff

    tt_best = _tt_best(key)
    moves   = _ordered_moves(board, tt_best, ply)

    orig_alpha = alpha
    best_move: Optional[chess.Move] = None

    for i, move in enumerate(moves):
        score = _pvs_score(board, move, depth, alpha, beta, ply, i == 0)
        if score > alpha:
            alpha     = score
            best_move = move
        if alpha >= beta:
            return _beta_cutoff(board, move, key, depth, beta, ply)

    flag = _TT_EXACT if alpha > orig_alpha else _TT_UPPER
    _tt_store(key, depth, alpha, flag, best_move)
    return alpha


# ── Root: iterative deepening ──────────────────────────────────────────────

def _iterative_deepening(
    board: chess.Board, max_depth: int, time_limit: float
) -> Optional[chess.Move]:
    global _deadline
    _deadline = time.monotonic() + time_limit

    # Reset killers between searches
    for i in range(_MAX_PLY):
        _killers[i] = [None, None]

    best_move: Optional[chess.Move] = None

    # Start at depth 2 so the first result is already meaningful
    for depth in range(2, max_depth + 1):
        try:
            candidate = _root_search(board, depth)
            if candidate is not None:
                best_move = candidate
        except _TimeUp:
            break

    return best_move


def _root_search(board: chess.Board, depth: int) -> Optional[chess.Move]:
    """One complete root search at the given depth."""
    alpha     = -_INF
    beta      = _INF
    best_move: Optional[chess.Move] = None
    tt_best   = _tt_best(board.zobrist_hash())
    moves     = _ordered_moves(board, tt_best, 0)

    for move in moves:
        board.push(move)
        try:
            score = -_negamax(board, depth - 1, -beta, -alpha, 1)
        finally:
            board.pop()
        if score > alpha:
            alpha     = score
            best_move = move

    return best_move


# ── Difficulty strategies ──────────────────────────────────────────────────

_DIFFICULTY: dict[str, tuple[float, int]] = {
    # (time_limit_seconds, max_depth)
    "easy":      (0.15, 2),
    "medium":    (1.0,  6),
    "chaos":     (0.4,  3),
    "hard":      (2.5,  8),
    "advanced":  (5.0, 10),
    "stockfish": (5.0, 10),
}


def _easy_move(board: chess.Board) -> Optional[chess.Move]:
    """Shallow search + random choice among the top 3 moves."""
    moves = list(board.legal_moves)
    if not moves:
        return None
    scored: list[tuple[int, chess.Move]] = []
    for move in moves:
        board.push(move)
        s = -_evaluate(board)
        board.pop()
        scored.append((s, move))
    scored.sort(key=lambda x: x[0], reverse=True)
    _, chosen = random.choice(scored[:3])
    return chosen


def _chaos_move(board: chess.Board, time_limit: float, max_depth: int) -> Optional[chess.Move]:
    """Minimax search biased heavily toward captures and checks."""
    global _deadline
    _deadline = time.monotonic() + time_limit
    for i in range(_MAX_PLY):
        _killers[i] = [None, None]

    best_move: Optional[chess.Move] = None
    for depth in range(2, max_depth + 1):
        try:
            best_move = _chaos_root(board, depth) or best_move
        except _TimeUp:
            break
    return best_move


def _chaos_aggression_bonus(board: chess.Board, move: chess.Move) -> int:
    """Extra score awarded for aggressive moves in chaos mode."""
    bonus = 200 if board.is_capture(move) else 0
    bonus += 120 if board.gives_check(move) else 0
    return bonus


def _chaos_root(board: chess.Board, depth: int) -> Optional[chess.Move]:
    moves = list(board.legal_moves)
    if not moves:
        return None
    scored: list[tuple[int, chess.Move]] = []
    for move in moves:
        board.push(move)
        try:
            s = -_negamax(board, depth - 1, -_INF, _INF, 1)
        finally:
            board.pop()
        s += _chaos_aggression_bonus(board, move)
        scored.append((s, move))
    scored.sort(key=lambda x: x[0], reverse=True)
    _, chosen = random.choice(scored[:2])
    return chosen


# ── Public API ─────────────────────────────────────────────────────────────

def get_bot_move(fen: str, difficulty: str) -> Optional[str]:
    """Compute a move for the given FEN and difficulty.  Returns UCI string or None."""
    board = chess.Board(fen)
    if not any(board.legal_moves):
        return None

    time_limit, max_depth = _DIFFICULTY.get(difficulty, (1.0, 6))

    if difficulty == "easy":
        move = _easy_move(board)
    elif difficulty == "chaos":
        move = _chaos_move(board, time_limit, max_depth)
    else:
        move = _iterative_deepening(board, max_depth, time_limit)

    # [MONAD] Fallback: pick any legal move rather than returning None
    if move is None:
        move = next(iter(board.legal_moves), None)

    uci = move.uci() if move else None
    print(f"[chess_ai] difficulty={difficulty} move={uci}", flush=True)
    return uci
