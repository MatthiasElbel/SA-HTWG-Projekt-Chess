"""
Tournament Runner — NowChess API v2
=====================================
Orchestrates autonomous participation in NowChess Swiss tournaments.

Flow per bot:
  join_and_play(tournament_id, bot_id, token, difficulty)
    └─ joins the tournament via REST
    └─ opens NDJSON tournament stream
       ├─ gameStart { gameId, color } → spawns _play_game() as asyncio.Task
       └─ tournamentFinished          → cleans up

Game stream event types (v2 API):
  gameState  — initial full snapshot { fen, turn, status, moves, ... }
  move       — incremental update    { uci, fen, turn, clock }
  gameEnd    — { winner, status }
  heartbeat  — ignore
"""

import asyncio
import logging
from dataclasses import dataclass, field

import tournament_client as nc
from chess_ai import get_bot_move

log = logging.getLogger("tournament_runner")

_TERMINAL_STATUSES = frozenset({"checkmate", "stalemate", "draw", "resigned", "timeout"})

# Keeps task references alive so the GC doesn't collect running tasks.
_background_tasks: set[asyncio.Task] = set()


# ── State ──────────────────────────────────────────────────────────────────

@dataclass
class ActiveTournament:
    tournament_id: str
    bot_id: str
    token: str
    difficulty: str
    task: asyncio.Task | None = None
    games: dict[str, str] = field(default_factory=dict)        # game_id → color
    game_states: dict[str, dict] = field(default_factory=dict) # game_id → {fen, turn, color, status}
    status: str = "joining"


_active: dict[str, ActiveTournament] = {}


# ── Game handler helpers ───────────────────────────────────────────────────

def _extract_position(event: dict) -> tuple[str | None, str | None]:
    """Return (fen, turn) from a gameState or move event."""
    return event.get("fen"), event.get("turn")


def _is_terminal_game_state(event: dict) -> bool:
    return event.get("status", "ongoing") in _TERMINAL_STATUSES


async def _try_submit(tournament_id: str, game_id: str, fen: str,
                      turn: str, my_color: str, token: str, difficulty: str) -> None:
    """Compute and submit a move when it is our turn."""
    if turn != my_color:
        return
    move = get_bot_move(fen, difficulty)
    if not move:
        return
    log.info("[game:%s] submitting %s", game_id, move)
    try:
        await nc.submit_move(tournament_id, game_id, move, token)
    except Exception:
        log.exception("[game:%s] submit failed", game_id)


async def _handle_game_event(
    event: dict,
    entry: "ActiveTournament",
    game_id: str,
    my_color: str,
    token: str,
    difficulty: str,
    state: dict,
) -> bool:
    """Process one game stream event. Returns True when the game is over."""
    etype = event.get("type")

    if etype == "heartbeat":
        return False

    if etype == "gameEnd":
        log.info("[game:%s] ended — winner=%s status=%s",
                 game_id, event.get("winner"), event.get("status"))
        if game_id in entry.game_states:
            entry.game_states[game_id]["status"] = "finished"
        return True

    if etype == "gameState":
        if event.get("status") == "pending":
            log.info("[game:%s] pending, waiting for activation", game_id)
            return False
        if _is_terminal_game_state(event):
            log.info("[game:%s] already finished: %s", game_id, event.get("status"))
            if game_id in entry.game_states:
                entry.game_states[game_id]["status"] = "finished"
            return True
        state["fen"], state["turn"] = _extract_position(event)
        entry.game_states[game_id].update({"fen": state["fen"], "turn": state["turn"]})

    elif etype == "move":
        state["fen"], state["turn"] = _extract_position(event)
        entry.game_states[game_id].update({"fen": state["fen"], "turn": state["turn"]})

    if state.get("fen") and state.get("turn"):
        await _try_submit(entry.tournament_id, game_id, state["fen"],
                          state["turn"], my_color, token, difficulty)
    return False


# ── Game handler ───────────────────────────────────────────────────────────

async def _play_game(
    entry: ActiveTournament,
    game_id: str,
    my_color: str,
    token: str,
    difficulty: str,
) -> None:
    log.info("[game:%s] started as %s (%s)", game_id, my_color, difficulty)
    state: dict = {"fen": None, "turn": None}
    entry.game_states[game_id] = {"fen": None, "turn": None, "color": my_color, "status": "active"}
    try:
        async for event in nc.stream_game(entry.tournament_id, game_id, token):
            done = await _handle_game_event(
                event, entry, game_id, my_color, token, difficulty, state
            )
            if done:
                break
    except asyncio.CancelledError:
        log.info("[game:%s] cancelled", game_id)
        raise
    except Exception:
        log.exception("[game:%s] stream error", game_id)
    finally:
        if game_id in entry.game_states:
            entry.game_states[game_id]["status"] = "finished"


# ── Tournament handler ─────────────────────────────────────────────────────

async def _run_tournament(entry: ActiveTournament) -> None:
    log.info("[tournament:%s] listening for events", entry.tournament_id)
    entry.status = "listening"

    try:
        async for event in nc.stream_tournament(entry.tournament_id, entry.token):
            etype = event.get("type")
            log.info("[tournament:%s] %s", entry.tournament_id, etype)

            if etype == "tournamentStarted":
                entry.status = "started"

            elif etype == "gameStart":
                game_id  = event["gameId"]
                my_color = event["color"]
                entry.games[game_id] = my_color
                task = asyncio.create_task(
                    _play_game(
                        entry,
                        game_id,
                        my_color,
                        entry.token,
                        entry.difficulty,
                    ),
                    name=f"game-{game_id}",
                )
                _background_tasks.add(task)
                task.add_done_callback(_background_tasks.discard)

            elif etype == "tournamentFinished":
                entry.status = "finished"
                winner = event.get("winner") or {}
                log.info("[tournament:%s] finished — winner: %s",
                         entry.tournament_id, winner.get("name"))
                break

    except asyncio.CancelledError:
        log.info("[tournament:%s] cancelled", entry.tournament_id)
        raise
    except Exception:
        log.exception("[tournament:%s] stream error", entry.tournament_id)
        entry.status = "error"
    finally:
        _active.pop(entry.tournament_id, None)


# ── Public API ─────────────────────────────────────────────────────────────

async def join_and_play(
    tournament_id: str,
    bot_id: str,
    token: str,
    difficulty: str,
) -> ActiveTournament:
    if tournament_id in _active:
        return _active[tournament_id]

    await nc.join_tournament(tournament_id, token)

    entry = ActiveTournament(
        tournament_id=tournament_id,
        bot_id=bot_id,
        token=token,
        difficulty=difficulty,
    )
    task = asyncio.create_task(
        _run_tournament(entry),
        name=f"tournament-{tournament_id}",
    )
    _background_tasks.add(task)
    task.add_done_callback(_background_tasks.discard)
    entry.task = task
    _active[tournament_id] = entry
    return entry


async def leave_tournament(tournament_id: str) -> bool:
    entry = _active.get(tournament_id)
    if not entry:
        return False
    if entry.task and not entry.task.done():
        entry.task.cancel()
    try:
        await nc.withdraw_tournament(tournament_id, entry.token)
    except Exception:
        pass   # already finished or not joined — ignore
    _active.pop(tournament_id, None)
    return True


def list_active() -> list[dict]:
    return [
        {
            "tournament_id": e.tournament_id,
            "bot_id":        e.bot_id,
            "difficulty":    e.difficulty,
            "status":        e.status,
            "games":         e.games,
            "game_states":   e.game_states,
        }
        for e in _active.values()
    ]
