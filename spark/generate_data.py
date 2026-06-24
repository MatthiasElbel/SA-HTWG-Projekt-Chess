#!/usr/bin/env python3
"""
Generate sample chess game data for Spark analytics.

Produces:
  data/chess_games.csv  — one row per completed game
  data/chess_moves.csv  — one row per half-move (ply)

The schema mirrors the Scala side:
  chess_games  ≈ GameRecord  (id, status, winner, total_plies, …)
  chess_moves  ≈ ChessMoveMsg (gameId, ply, move, status, balance)
"""

import csv
import os
import random
import uuid
from datetime import datetime, timedelta

random.seed(42)

PLAYERS = ["Alice", "Bob", "Carol", "Dave", "Eve", "Frank"]

# (winner, status, weight)
OUTCOME_TABLE = [
    ("White",     "Checkmate", 0.35),
    ("Black",     "Checkmate", 0.30),
    ("Draw",      "Draw",      0.15),
    ("Stalemate", "Stalemate", 0.10),
    ("Draw",      "Draw",      0.10),   # 50-move rule / repetition
]

_FILES  = "abcdefgh"
_RANKS  = "12345678"


def _weighted_choice(table):
    r = random.random()
    cumulative = 0.0
    for winner, status, weight in table:
        cumulative += weight
        if r <= cumulative:
            return winner, status
    return table[-1][0], table[-1][1]


def _random_uci_move() -> str:
    return (random.choice(_FILES) + random.choice(_RANKS)
            + random.choice(_FILES) + random.choice(_RANKS))


def _generate_game(created_at: datetime) -> dict:
    game_id = str(uuid.uuid4())[:8]
    white   = random.choice(PLAYERS)
    black   = random.choice([p for p in PLAYERS if p != white])
    winner, status = _weighted_choice(OUTCOME_TABLE)

    total_plies  = random.randint(22, 190)
    checks       = random.randint(0, max(0, total_plies // 12))
    final_balance = random.randint(-25, 25)

    # Bias balance sign to match outcome (doesn't have to be exact — chess is subtle)
    if winner == "White":
        final_balance = abs(final_balance)
    elif winner == "Black":
        final_balance = -abs(final_balance)

    return {
        "game_id":       game_id,
        "player_white":  white,
        "player_black":  black,
        "winner":        winner,
        "status":        status,
        "total_plies":   total_plies,
        "checks":        checks,
        "final_balance": final_balance,
        "created_at":    created_at.strftime("%Y-%m-%dT%H:%M:%S"),
    }


def _generate_moves(game_id: str, total_plies: int) -> list[dict]:
    rows    = []
    balance = 0
    for ply in range(1, total_plies + 1):
        balance = max(-39, min(39, balance + random.randint(-2, 2)))
        if ply == total_plies:
            status = random.choice(["Checkmate", "Stalemate", "Draw"])
        elif random.random() < 0.04:
            status = "Check"
        else:
            status = "InProgress"
        rows.append({
            "game_id": game_id,
            "ply":     ply,
            "move":    _random_uci_move(),
            "status":  status,
            "balance": balance,
        })
    return rows


def main():
    os.makedirs("data", exist_ok=True)

    now    = datetime.now()
    games  = [_generate_game(now - timedelta(hours=random.randint(0, 720)))
              for _ in range(150)]

    all_moves: list[dict] = []
    for g in games:
        all_moves.extend(_generate_moves(g["game_id"], g["total_plies"]))

    with open("data/chess_games.csv", "w", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=games[0].keys())
        writer.writeheader()
        writer.writerows(games)

    with open("data/chess_moves.csv", "w", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=all_moves[0].keys())
        writer.writeheader()
        writer.writerows(all_moves)

    print(f"Generated {len(games)} games  →  data/chess_games.csv")
    print(f"Generated {len(all_moves)} moves →  data/chess_moves.csv")


if __name__ == "__main__":
    main()
