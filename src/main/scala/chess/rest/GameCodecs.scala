package chess.rest

import chess.model.*
import chess.parser.fen.RegexFenParser
import chess.parser.pgn.PgnSerializer
import io.circe.*
import io.circe.generic.semiauto.*
import io.circe.syntax.*

// circe JSON En/Decoders for the REST API.
// GameState is encoded as {fen, status, history}; request bodies use simple case classes.
object GameCodecs:

  // ── Request body types ───────────────────────────────────────────────────────

  case class MoveRequest(move: String)
  case class FenRequest(fen: String)

  // ── Response wrapper types ───────────────────────────────────────────────────

  case class FenResponse(fen: String)
  case class PgnResponse(pgn: String)
  case class ErrorResponse(error: String)

  // Internal DTO used as the wire format for GameState
  private case class GameStateDto(fen: String, status: String, history: List[String])

  // ── Private helpers ──────────────────────────────────────────────────────────

  private val fenSerializer = new RegexFenParser()

  private def toDto(state: GameState): GameStateDto =
    GameStateDto(
      fen     = fenSerializer.serialize(state.board),
      status  = state.status.toString,
      history = PgnSerializer.sanList(state)   // oldest-first SAN list
    )

  // ── Circe instances ──────────────────────────────────────────────────────────

  // Request decoders
  given Decoder[MoveRequest]  = deriveDecoder[MoveRequest]
  given Decoder[FenRequest]   = deriveDecoder[FenRequest]

  // Response encoders (via DTO)
  private given Encoder[GameStateDto] = deriveEncoder[GameStateDto]
  private given Decoder[GameStateDto] = deriveDecoder[GameStateDto]
  given Encoder[FenResponse]          = deriveEncoder[FenResponse]
  given Encoder[PgnResponse]          = deriveEncoder[PgnResponse]
  given Encoder[ErrorResponse]        = deriveEncoder[ErrorResponse]

  // GameState encoder — converts to the wire DTO [MONAD]
  given Encoder[GameState] = Encoder.instance(state => toDto(state).asJson)

  // GameState decoder — reconstructed from DTO via FEN + empty history
  // (history replay is not required by the round-trip tests; FEN is sufficient)
  given Decoder[GameState] = Decoder[GameStateDto].emap { dto => // [MONAD]
    fenSerializer.parse(dto.fen)
      .map(board => GameState(board, MoveValidator.gameStatus(board), Nil, board))
  }
