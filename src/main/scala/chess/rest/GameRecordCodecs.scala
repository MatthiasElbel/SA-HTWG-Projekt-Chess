package chess.rest

import chess.db.GameRecord
import io.circe.*
import io.circe.generic.semiauto.*

// Circe JSON codecs for the game-record CRUD API.
object GameRecordCodecs:
  given Encoder[GameRecord] = deriveEncoder[GameRecord]
  given Decoder[GameRecord] = deriveDecoder[GameRecord]

  // Request body for create / update — id and timestamps are ignored on input
  case class GameRecordInput(fen: String, moves: List[String], status: String, pgn: String = "")
  given Decoder[GameRecordInput] = deriveDecoder[GameRecordInput]
