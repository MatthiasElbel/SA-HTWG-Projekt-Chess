#!/usr/bin/env python3
"""
Chess Stream Analytics — Step 2: Spark Structured Streaming from Kafka.

Reads two topics produced by the Scala ChessProducer (chess.stream package):
  chess.moves       — ChessMoveMsg  (every half-move)
  chess.game-events — ChessEventMsg (Check / Checkmate / Stalemate / Draw)

Runs three concurrent streaming queries:
  Q1  move_counts_per_game      — running totals per gameId (complete mode)
  Q2  event_distribution        — Check/Mate/etc counts (complete mode)
  Q3  windowed_status           — move volume + avg balance per 30-s window

Prerequisites:
  1. Kafka running (localhost:9092) — via docker-compose up kafka
  2. Seed data — sbt "runMain runChessProducer"  (produces to chess.moves / chess.game-events)
  3. Spark with Kafka connector:

     pip install pyspark==3.5.4
     spark-submit \\
       --packages org.apache.spark:spark-sql-kafka-0-10_2.12:3.5.4 \\
       chess_stream_analytics.py

     OR run directly (PySpark auto-downloads the package):
     python chess_stream_analytics.py

The script sets spark.jars.packages so it works with plain `python` too.
Checkpoints land in /tmp/chess-spark-checkpoints/ (safe to delete between runs).
"""

import os

from pyspark.sql import SparkSession
from pyspark.sql import functions as F
from pyspark.sql.types import (
    StructType, StructField,
    StringType, IntegerType,
)

# ── Config ────────────────────────────────────────────────────────────────────
# KAFKA_BOOTSTRAP_SERVERS: "kafka:9092" inside Docker, "localhost:9092" locally

KAFKA_BOOTSTRAP   = os.getenv("KAFKA_BOOTSTRAP_SERVERS", "localhost:9092")
MOVES_TOPIC       = "chess.moves"
EVENTS_TOPIC      = "chess.game-events"
CHECKPOINT_BASE   = "/tmp/chess-spark-checkpoints"
KAFKA_PACKAGE     = "org.apache.spark:spark-sql-kafka-0-10_2.12:3.5.4"

# ── Schemas — mirror KafkaConfig.scala ───────────────────────────────────────
#
# ChessMoveMsg:  gameId, ply, move, fen, status, balance
# ChessEventMsg: gameId, ply, eventType, move, fen

move_schema = StructType([
    StructField("gameId",  StringType(),  nullable=True),
    StructField("ply",     IntegerType(), nullable=True),
    StructField("move",    StringType(),  nullable=True),
    StructField("fen",     StringType(),  nullable=True),
    StructField("status",  StringType(),  nullable=True),
    StructField("balance", IntegerType(), nullable=True),
])

event_schema = StructType([
    StructField("gameId",    StringType(),  nullable=True),
    StructField("ply",       IntegerType(), nullable=True),
    StructField("eventType", StringType(),  nullable=True),
    StructField("move",      StringType(),  nullable=True),
    StructField("fen",       StringType(),  nullable=True),
])

# ── Session ───────────────────────────────────────────────────────────────────

spark = (
    SparkSession.builder
    .appName("ChessStreamAnalytics")
    .master("local[4]")
    # auto-download Kafka connector if not already on classpath
    .config("spark.jars.packages", KAFKA_PACKAGE)
    .config("spark.sql.streaming.checkpointLocation", CHECKPOINT_BASE)
    .getOrCreate()
)
spark.sparkContext.setLogLevel("WARN")

# ── Sources ───────────────────────────────────────────────────────────────────

def _kafka_source(topic: str):
    return (
        spark.readStream
        .format("kafka")
        .option("kafka.bootstrap.servers", KAFKA_BOOTSTRAP)
        .option("subscribe", topic)
        .option("startingOffsets", "earliest")
        .option("failOnDataLoss", "false")
        .load()
    )


# chess.moves → parse JSON → add event-time watermark
moves = (
    _kafka_source(MOVES_TOPIC)
    .select(
        F.from_json(F.col("value").cast("string"), move_schema).alias("m"),
        F.col("timestamp"),                         # Kafka record timestamp → event time
    )
    .select("m.*", "timestamp")
    .withWatermark("timestamp", "30 seconds")       # late-data tolerance
)

# chess.game-events → parse JSON → watermark
events = (
    _kafka_source(EVENTS_TOPIC)
    .select(
        F.from_json(F.col("value").cast("string"), event_schema).alias("e"),
        F.col("timestamp"),
    )
    .select("e.*", "timestamp")
    .withWatermark("timestamp", "30 seconds")
)

# ── Query 1 — Running move count + avg balance per game ───────────────────────
#
# outputMode=complete: re-emit the full result table every trigger.
# Useful for a dashboard that always wants the current leaderboard.

move_counts = (
    moves
    .groupBy("gameId")
    .agg(
        F.count("*").alias("total_moves"),
        F.round(F.avg("balance"), 1).alias("avg_balance"),
        F.last("status").alias("last_status"),
        F.max("ply").alias("max_ply"),
    )
    .orderBy(F.desc("total_moves"))
)

q1 = (
    move_counts.writeStream
    .outputMode("complete")
    .format("console")
    .option("truncate", False)
    .option("numRows", 15)
    .queryName("Q1_move_counts_per_game")
    .trigger(processingTime="5 seconds")
    .start()
)

# ── Query 2 — Event-type distribution (Check / Checkmate / Stalemate / Draw) ──

event_dist = (
    events
    .groupBy("eventType")
    .agg(F.count("*").alias("count"))
    .orderBy(F.desc("count"))
)

q2 = (
    event_dist.writeStream
    .outputMode("complete")
    .format("console")
    .option("truncate", False)
    .queryName("Q2_event_distribution")
    .trigger(processingTime="5 seconds")
    .start()
)

# ── Query 3 — 30-second tumbling window: move volume + avg balance per status ─
#
# Groups by (time window, status) so we can see how many InProgress / Check /
# Checkmate moves arrive per 30-second burst — useful for spotting endgame spikes.

windowed = (
    moves
    .groupBy(
        F.window("timestamp", "30 seconds"),
        "status",
    )
    .agg(
        F.count("*").alias("move_count"),
        F.round(F.avg("balance"), 1).alias("avg_balance"),
    )
    .select(
        F.col("window.start").alias("window_start"),
        F.col("window.end").alias("window_end"),
        "status",
        "move_count",
        "avg_balance",
    )
    .orderBy("window_start", "status")
)

q3 = (
    windowed.writeStream
    .outputMode("complete")
    .format("console")
    .option("truncate", False)
    .queryName("Q3_windowed_status")
    .trigger(processingTime="10 seconds")
    .start()
)

# ── Start ─────────────────────────────────────────────────────────────────────

print(f"""
╔═══════════════════════════════════════════════╗
║     Chess Stream Analytics — running          ║
║  broker : {KAFKA_BOOTSTRAP:<35}║
║  topics : {MOVES_TOPIC}, {EVENTS_TOPIC:<14}║
╠═══════════════════════════════════════════════╣
║  Q1  move counts per game   (every 5 s)       ║
║  Q2  event distribution     (every 5 s)       ║
║  Q3  windowed status 30 s   (every 10 s)      ║
╠═══════════════════════════════════════════════╣
║  Seed data: sbt "runMain runChessProducer"    ║
║  Stop     : Ctrl-C                            ║
╚═══════════════════════════════════════════════╝
""")

spark.streams.awaitAnyTermination()
