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


# ── Entry point ────────────────────────────────────────────────────────────

if __name__ == "__main__":
    import uvicorn
    port = int(os.getenv("PORT", "8090"))
    uvicorn.run("main:app", host="0.0.0.0", port=port, reload=False)
