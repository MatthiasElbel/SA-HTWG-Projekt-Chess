package chess.rest

import cats.effect.IO
import cats.implicits.*
import chess.db.{GameRecord, GameStateDAO}
import chess.rest.GameRecordCodecs.GameRecordInput
import io.circe.syntax.*
import org.http4s.*
import org.http4s.circe.CirceEntityCodec.*
import org.http4s.dsl.io.*
import GameRecordCodecs.given

// CRUD routes for persisted game records.
// POST   /api/games          → create
// GET    /api/games          → list all
// GET    /api/games/:id      → get by id
// PUT    /api/games/:id      → full update
// DELETE /api/games/:id      → delete
object GameRecordRoutes:

  def routes(dao: GameStateDAO): HttpRoutes[IO] =
    HttpRoutes.of[IO] {

      // ── POST /api/games ──────────────────────────────────────────────────────
      case req @ POST -> Root / "api" / "games" =>
        req.as[GameRecordInput]
          .flatMap { input =>
            val record = GameRecord.create(input.fen, input.moves, input.status, input.pgn)
            dao.create(record)
          }
          .flatMap(r => Created(r.asJson))
          .handleErrorWith(_ => BadRequest(GameCodecs.ErrorResponse("Invalid request body").asJson))

      // ── GET /api/games ───────────────────────────────────────────────────────
      case GET -> Root / "api" / "games" =>
        dao.findAll().flatMap(rs => Ok(rs.asJson))

      // ── GET /api/games/:id ───────────────────────────────────────────────────
      case GET -> Root / "api" / "games" / id =>
        dao.findById(id).flatMap:  // [MONAD]
          case Some(r) => Ok(r.asJson)
          case None    => NotFound(GameCodecs.ErrorResponse(s"Game $id not found").asJson)

      // ── PUT /api/games/:id ───────────────────────────────────────────────────
      case req @ PUT -> Root / "api" / "games" / id =>
        req.as[GameRecordInput]
          .flatMap { input =>
            val record = GameRecord.create(input.fen, input.moves, input.status, input.pgn)
            dao.update(id, record)
          }
          .flatMap:  // [MONAD]
            case Some(r) => Ok(r.asJson)
            case None    => NotFound(GameCodecs.ErrorResponse(s"Game $id not found").asJson)
          .handleErrorWith(_ => BadRequest(GameCodecs.ErrorResponse("Invalid request body").asJson))

      // ── DELETE /api/games/:id ────────────────────────────────────────────────
      case DELETE -> Root / "api" / "games" / id =>
        dao.delete(id).flatMap:  // [MONAD]
          case true  => NoContent()
          case false => NotFound(GameCodecs.ErrorResponse(s"Game $id not found").asJson)
    }
