"""
NowChess Tournament Client — API v2.0
======================================
Async HTTP client for the NowChess Tournament API.
Streaming endpoints yield parsed dicts from NDJSON lines.

Environment variables:
  NOWCHESS_URL  — base URL  (default: http://141.37.123.132:8086)
"""

import json
import os
from collections.abc import AsyncIterator

import httpx

NOWCHESS_URL: str = os.getenv("NOWCHESS_URL", "http://141.37.123.132:8086").rstrip("/")


def _auth(token: str) -> dict[str, str]:
    return {"Authorization": f"Bearer {token}"}


# ── Auth ───────────────────────────────────────────────────────────────────

async def register(name: str, is_bot: bool = True) -> dict:
    """Register a new identity and return {id, token}."""
    async with httpx.AsyncClient() as c:
        r = await c.post(
            f"{NOWCHESS_URL}/api/auth/register",
            json={"name": name, "isBot": is_bot},
        )
        r.raise_for_status()
        return r.json()


# ── Tournament REST ────────────────────────────────────────────────────────

async def list_tournaments() -> dict:
    async with httpx.AsyncClient() as c:
        r = await c.get(f"{NOWCHESS_URL}/api/tournament")
        r.raise_for_status()
        return r.json()


async def get_tournament(tournament_id: str) -> dict:
    async with httpx.AsyncClient() as c:
        r = await c.get(f"{NOWCHESS_URL}/api/tournament/{tournament_id}")
        r.raise_for_status()
        return r.json()


async def join_tournament(tournament_id: str, token: str) -> dict:
    async with httpx.AsyncClient() as c:
        r = await c.post(
            f"{NOWCHESS_URL}/api/tournament/{tournament_id}/join",
            headers=_auth(token),
        )
        if r.status_code == 409:   # already joined — treat as success
            return {"status": "already_joined"}
        r.raise_for_status()
        return r.json()


async def withdraw_tournament(tournament_id: str, token: str) -> dict:
    async with httpx.AsyncClient() as c:
        r = await c.post(
            f"{NOWCHESS_URL}/api/tournament/{tournament_id}/withdraw",
            headers=_auth(token),
        )
        r.raise_for_status()
        return r.json()


# ── Game REST (v2: tournament-scoped) ─────────────────────────────────────

async def get_game(tournament_id: str, game_id: str) -> dict:
    async with httpx.AsyncClient() as c:
        r = await c.get(
            f"{NOWCHESS_URL}/api/tournament/{tournament_id}/game/{game_id}",
        )
        r.raise_for_status()
        return r.json()


async def submit_move(tournament_id: str, game_id: str, uci: str, token: str) -> dict:
    """Submit a UCI move for a game in the given tournament."""
    async with httpx.AsyncClient() as c:
        r = await c.post(
            f"{NOWCHESS_URL}/api/tournament/{tournament_id}/game/{game_id}/move/{uci}",
            headers=_auth(token),
        )
        r.raise_for_status()
        return r.json()


# ── NDJSON streams ─────────────────────────────────────────────────────────

async def stream_tournament(tournament_id: str, token: str) -> AsyncIterator[dict]:
    """Stream TournamentEvent objects for the given tournament."""
    async with httpx.AsyncClient(timeout=None) as c:
        async with c.stream(
            "GET",
            f"{NOWCHESS_URL}/api/tournament/{tournament_id}/stream",
            headers=_auth(token),
        ) as r:
            r.raise_for_status()
            async for line in r.aiter_lines():
                line = line.strip()
                if line:
                    yield json.loads(line)


async def stream_game(tournament_id: str, game_id: str, token: str) -> AsyncIterator[dict]:
    """Stream GameEvent objects for a specific game (v2 tournament-scoped endpoint)."""
    async with httpx.AsyncClient(timeout=None) as c:
        async with c.stream(
            "GET",
            f"{NOWCHESS_URL}/api/tournament/{tournament_id}/game/{game_id}/stream",
            headers=_auth(token),
        ) as r:
            r.raise_for_status()
            async for line in r.aiter_lines():
                line = line.strip()
                if line:
                    yield json.loads(line)


async def stream_results(tournament_id: str) -> AsyncIterator[dict]:
    """Stream Result objects for a tournament (no auth required)."""
    async with httpx.AsyncClient(timeout=None) as c:
        async with c.stream(
            "GET",
            f"{NOWCHESS_URL}/api/tournament/{tournament_id}/results",
        ) as r:
            r.raise_for_status()
            async for line in r.aiter_lines():
                line = line.strip()
                if line:
                    yield json.loads(line)
