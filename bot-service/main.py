"""
Chess Bot Microservice
======================
FastAPI service exposing AI bot opponents with different personalities.

Endpoints:
  GET  /bots                    → list all bots
  GET  /bots/{id}               → single bot info
  POST /bots/{id}/move          ← {fen}  → {move}
  POST /bots/{id}/taunt         ← {fen, event} → {message}
  GET  /health                  → {status: "ok"}

Default port: 8090 (override with PORT env var)
"""

import os
from contextlib import asynccontextmanager

from dotenv import load_dotenv
from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel

from bots import BOT_REGISTRY
from chess_ai import get_bot_move
import tournament_client as nc
import tournament_runner as runner

load_dotenv()


# ── Startup / shutdown ─────────────────────────────────────────────────────

@asynccontextmanager
async def lifespan(_app: FastAPI):
    api_key = os.getenv("ANTHROPIC_API_KEY", "")
    if api_key:
        print("✓ Anthropic API key found — Claude taunts enabled")
    else:
        print("⚠  No ANTHROPIC_API_KEY — using fallback taunts")
    yield


app = FastAPI(title="Chess Bot Service", version="1.0.0", lifespan=lifespan)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)


# ── Request / response models ──────────────────────────────────────────────

class MoveRequest(BaseModel):
    fen: str

class TauntRequest(BaseModel):
    fen: str
    event: str   # see bots.py for valid events


# ── Routes ─────────────────────────────────────────────────────────────────

@app.get("/health")
def health():
    return {"status": "ok"}


@app.get("/bots")
def list_bots():
    return [b.to_dict() for b in BOT_REGISTRY.values()]


@app.get("/bots/{bot_id}")
def get_bot(bot_id: str):
    bot = BOT_REGISTRY.get(bot_id)
    if bot is None:
        raise HTTPException(status_code=404, detail=f"Bot '{bot_id}' not found")
    return bot.to_dict()


@app.post("/bots/{bot_id}/move")
def request_move(bot_id: str, req: MoveRequest):
    bot = BOT_REGISTRY.get(bot_id)
    if bot is None:
        raise HTTPException(status_code=404, detail=f"Bot '{bot_id}' not found")
    move = get_bot_move(req.fen, bot.difficulty)
    if move is None:
        raise HTTPException(status_code=422, detail="No legal moves available")
    return {"move": move}


@app.post("/bots/{bot_id}/taunt")
async def request_taunt(bot_id: str, req: TauntRequest):
    bot = BOT_REGISTRY.get(bot_id)
    if bot is None:
        raise HTTPException(status_code=404, detail=f"Bot '{bot_id}' not found")
    message = await bot.generate_taunt(req.fen, req.event)
    return {"message": message}


@app.post("/bots/{bot_id}/reset")
def reset_bot(bot_id: str):
    """Clear message history so the bot starts fresh (no repeated taunts)."""
    bot = BOT_REGISTRY.get(bot_id)
    if bot is None:
        raise HTTPException(status_code=404, detail=f"Bot '{bot_id}' not found")
    bot.reset_history()
    return {"ok": True}


# ── Tournament endpoints ───────────────────────────────────────────────────

class RegisterBotRequest(BaseModel):
    name: str
    is_bot: bool = True


class JoinRequest(BaseModel):
    bot_id: str
    token: str
    difficulty: str = ""   # empty → use bot's default difficulty


@app.post("/tournament/register")
async def register_identity(req: RegisterBotRequest):
    """Register a new identity on the NowChess server and return {id, token}."""
    return await nc.register(req.name, req.is_bot)


@app.get("/tournament")
async def get_tournaments():
    """List all NowChess tournaments (no auth required)."""
    return await nc.list_tournaments()


@app.get("/tournament/active")
def get_active_tournaments():
    """List tournaments this service is currently participating in."""
    return runner.list_active()


@app.get(
    "/tournament/{tournament_id}",
    responses={404: {"description": "Tournament not found"}},
)
async def get_tournament(tournament_id: str):
    """Get details for a specific NowChess tournament."""
    try:
        return await nc.get_tournament(tournament_id)
    except Exception as exc:
        raise HTTPException(status_code=404, detail=str(exc)) from exc


@app.post(
    "/tournament/{tournament_id}/join",
    responses={404: {"description": "Bot not found"}},
)
async def join_tournament(tournament_id: str, req: JoinRequest):
    """
    Join a NowChess tournament and start playing autonomously.
    The bot listens to the tournament stream and responds to every gameStart event.
    """
    bot = BOT_REGISTRY.get(req.bot_id)
    if bot is None:
        raise HTTPException(status_code=404, detail=f"Bot '{req.bot_id}' not found")

    difficulty = req.difficulty or bot.difficulty
    entry = await runner.join_and_play(tournament_id, req.bot_id, req.token, difficulty)
    return {
        "ok":            True,
        "tournament_id": entry.tournament_id,
        "bot_id":        entry.bot_id,
        "difficulty":    entry.difficulty,
        "status":        entry.status,
    }


@app.delete(
    "/tournament/{tournament_id}/leave",
    responses={404: {"description": "Not participating in this tournament"}},
)
async def leave_tournament(tournament_id: str):
    """Withdraw from a tournament and stop all associated game tasks."""
    ok = await runner.leave_tournament(tournament_id)
    if not ok:
        raise HTTPException(status_code=404, detail="Not participating in this tournament")
    return {"ok": True}


@app.get("/tournament/{tournament_id}/results")
async def get_tournament_results(tournament_id: str):
    """Fetch final standings from NowChess and return as JSON array."""
    results = []
    async for row in nc.stream_results(tournament_id):
        results.append(row)
    return results


# ── Entry point ────────────────────────────────────────────────────────────

if __name__ == "__main__":
    import uvicorn
    port = int(os.getenv("PORT", "8090"))
    uvicorn.run("main:app", host="0.0.0.0", port=port, reload=False)
