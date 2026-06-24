#!/usr/bin/env python3
"""
Chess Batch Analytics — Step 1: read from CSV, aggregate game statistics.

Run:
  cd spark/
  python3 generate_data.py          # create data/ if not yet done
  pip install pyspark==3.5.4
  python3 chess_batch_analytics.py

Writes two outputs:
  - Console: pretty-printed tables
  - data/analytics.json: structured JSON consumed by spark-service
"""

import json
from datetime import datetime

from pyspark.sql import SparkSession
from pyspark.sql import functions as F

# ── Session ───────────────────────────────────────────────────────────────────

spark = (
    SparkSession.builder
    .appName("ChessBatchAnalytics")
    .master("local[*]")
    .getOrCreate()
)
spark.sparkContext.setLogLevel("WARN")

# ── Load ──────────────────────────────────────────────────────────────────────

games = spark.read.csv("data/chess_games.csv", header=True, inferSchema=True)
moves = spark.read.csv("data/chess_moves.csv", header=True, inferSchema=True)

total_games = games.count()
total_moves = moves.count()
print(f"\n═══ Chess Batch Analytics — {total_games} games, {total_moves} moves ═══\n")

# ── 1. Victory Distribution ───────────────────────────────────────────────────

print("── 1. Victory Distribution ───────────────────────────────────────────")
victory_df = (
    games
    .groupBy("winner")
    .agg(
        F.count("*").alias("count"),
        F.round(F.count("*") * 100.0 / total_games, 1).alias("pct"),
    )
    .orderBy(F.desc("count"))
)
victory_df.show()
victory_dist = [r.asDict() for r in victory_df.collect()]

# ── 2. Game Length Statistics ─────────────────────────────────────────────────

print("── 2. Game Length Statistics ─────────────────────────────────────────")
length_df = games.agg(
    F.round(F.avg("total_plies"), 1).alias("avg_plies"),
    F.min("total_plies").alias("min_plies"),
    F.max("total_plies").alias("max_plies"),
    F.round(F.stddev("total_plies"), 1).alias("stddev"),
)
length_df.show()
length_row = length_df.collect()[0].asDict()

# ── 3. Player Leaderboard ─────────────────────────────────────────────────────

print("── 3. Player Leaderboard ─────────────────────────────────────────────")

white_wins = (
    games.filter(F.col("winner") == "White")
    .groupBy("player_white").agg(F.count("*").alias("white_wins"))
    .withColumnRenamed("player_white", "player")
)
black_wins = (
    games.filter(F.col("winner") == "Black")
    .groupBy("player_black").agg(F.count("*").alias("black_wins"))
    .withColumnRenamed("player_black", "player")
)
games_as_white = (
    games.groupBy("player_white").agg(F.count("*").alias("games_as_white"))
    .withColumnRenamed("player_white", "player")
)
games_as_black = (
    games.groupBy("player_black").agg(F.count("*").alias("games_as_black"))
    .withColumnRenamed("player_black", "player")
)

leaderboard_df = (
    white_wins
    .join(black_wins,    on="player", how="outer")
    .join(games_as_white, on="player", how="outer")
    .join(games_as_black, on="player", how="outer")
    .na.fill(0)
    .withColumn("total_wins",  F.col("white_wins") + F.col("black_wins"))
    .withColumn("total_games", F.col("games_as_white") + F.col("games_as_black"))
    .withColumn(
        "win_rate",
        F.round(F.col("total_wins") * 100.0 / F.col("total_games"), 1),
    )
    .select("player", "total_wins", "white_wins", "black_wins", "total_games", "win_rate")
    .orderBy(F.desc("total_wins"), F.desc("win_rate"))
)
leaderboard_df.show()
leaderboard = [r.asDict() for r in leaderboard_df.collect()]

# ── 4. Material Balance per Outcome ──────────────────────────────────────────

print("── 4. Material Balance per Outcome ──────────────────────────────────")
balance_df = (
    games
    .groupBy("winner")
    .agg(
        F.round(F.avg("final_balance"), 2).alias("avg_balance"),
        F.round(F.avg(F.abs(F.col("final_balance"))), 2).alias("avg_abs_balance"),
        F.max(F.abs(F.col("final_balance"))).alias("max_decisive"),
    )
    .orderBy("winner")
)
balance_df.show()
balance_by_outcome = [r.asDict() for r in balance_df.collect()]

# ── 5. Highscore — most decisive games ───────────────────────────────────────

print("── 5. Highscore — Most One-Sided Games ──────────────────────────────")
decisive_df = (
    games
    .withColumn("decisiveness", F.abs(F.col("final_balance")))
    .orderBy(F.desc("decisiveness"))
    .select("game_id", "player_white", "player_black", "winner", "total_plies", "decisiveness")
    .limit(5)
)
decisive_df.show(truncate=False)
top_decisive = [r.asDict() for r in decisive_df.collect()]

# ── 6. Check Frequency ────────────────────────────────────────────────────────

print("── 6. Check Frequency per Outcome ───────────────────────────────────")
check_df = (
    games
    .groupBy("winner")
    .agg(
        F.round(F.avg("checks"), 2).alias("avg_checks"),
        F.max("checks").alias("max_checks"),
        F.sum("checks").alias("total_checks"),
    )
    .orderBy(F.desc("avg_checks"))
)
check_df.show()
check_frequency = [r.asDict() for r in check_df.collect()]

# ── 7. Balance Evolution over First 30 Plies ─────────────────────────────────

print("── 7. Avg Material Balance by Ply (first 30 plies) ──────────────────")
evolution_df = (
    moves
    .filter(F.col("ply") <= 30)
    .groupBy("ply")
    .agg(
        F.round(F.avg("balance"), 2).alias("avg_balance"),
        F.round(F.stddev("balance"), 2).alias("stddev"),
        F.count("*").alias("sample_size"),
    )
    .orderBy("ply")
)
evolution_df.show(30)
balance_evolution = [r.asDict() for r in evolution_df.collect()]

spark.stop()

# ── Write analytics.json ──────────────────────────────────────────────────────
#
# Same format the spark-service reads — "engine": "spark" distinguishes this
# from the pandas fallback the service computes itself.

analytics = {
    "generated_at": datetime.now().isoformat(),
    "engine": "spark",
    "total_games": total_games,
    "total_moves": total_moves,
    "victory_distribution": victory_dist,
    "game_length": length_row,
    "leaderboard": leaderboard,
    "balance_by_outcome": balance_by_outcome,
    "top_decisive_games": top_decisive,
    "check_frequency": check_frequency,
    "balance_evolution": balance_evolution,
}

with open("data/analytics.json", "w") as f:
    json.dump(analytics, f, indent=2)

print(f"\nWrote data/analytics.json  ({total_games} games, engine=spark)\nDone.")
