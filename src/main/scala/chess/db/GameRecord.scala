package chess.db

import java.time.Instant
import java.util.UUID

// Persistent representation of a chess game stored in the database.
// Moves are serialised as SAN strings (same format as the REST API returns).
case class GameRecord(
  id:        String,
  fen:       String,
  moves:     List[String],
  status:    String,
  pgn:       String,
  createdAt: Long,
  updatedAt: Long
)

object GameRecord:
  def create(fen: String, moves: List[String], status: String, pgn: String = ""): GameRecord =
    val now = Instant.now().toEpochMilli
    GameRecord(
      id        = UUID.randomUUID().toString,
      fen       = fen,
      moves     = moves,
      status    = status,
      pgn       = pgn,
      createdAt = now,
      updatedAt = now
    )
