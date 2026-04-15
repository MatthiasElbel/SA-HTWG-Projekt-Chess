package chess.rest

import cats.effect.Concurrent
import cats.implicits.*
import chess.controller.Controller
import chess.model.*
import chess.parser.fen.RegexFenParser
import chess.parser.pgn.PgnSerializer
import io.circe.syntax.*
import org.http4s.*
import org.http4s.circe.CirceEntityCodec.*
import org.http4s.dsl.Http4sDsl
import GameCodecs.given
import GameCodecs.{MoveRequest, FenRequest, FenResponse, PgnResponse, ErrorResponse}

// Http4s route definitions for the Chess REST API.
// All handlers are pure functions: F[Response[F]] with no direct mutation outside the controller.
object GameRoutes:

  private val fenSerializer = new RegexFenParser()

  // [CURRYING] controller is fixed once; request varies per call
  def routes[F[_]: Concurrent](controller: Controller): HttpRoutes[F] = // [CURRYING]
    val dsl = new Http4sDsl[F] {}
    import dsl.*

    HttpRoutes.of[F] {

      // ── GET /api/game/state ─────────────────────────────────────────────────
      case GET -> Root / "api" / "game" / "state" =>
        Ok(controller.currentState.asJson)

      // ── POST /api/game/move ─────────────────────────────────────────────────
      case req @ POST -> Root / "api" / "game" / "move" =>
        req.as[MoveRequest]
          .flatMap { mr =>
            controller.processMove(mr.move) match
              case MoveSuccess(state) => Ok((state: GameState).asJson)
              case MoveFailure(err)   =>
                UnprocessableEntity(ErrorResponse(err.message).asJson)
          }
          .handleErrorWith { _ =>
            BadRequest(ErrorResponse("Invalid JSON body").asJson)
          }

      // ── POST /api/game/reset ────────────────────────────────────────────────
      // Body is drained first so the HTTP/1.1 keep-alive connection stays clean
      // for the next request (un-consumed bytes would corrupt the TCP stream).
      case req @ POST -> Root / "api" / "game" / "reset" =>
        req.body.compile.drain.flatMap { _ =>
          controller.reset()
          Ok(controller.currentState.asJson)
        }

      // ── POST /api/game/load-fen ─────────────────────────────────────────────
      case req @ POST -> Root / "api" / "game" / "load-fen" =>
        req.as[FenRequest]
          .flatMap { fr =>
            fenSerializer.parse(fr.fen) match
              case Right(board) =>
                controller.loadBoard(board)
                Ok(controller.currentState.asJson)
              case Left(err) =>
                BadRequest(ErrorResponse(err).asJson)
          }
          .handleErrorWith { _ =>
            BadRequest(ErrorResponse("Invalid JSON body").asJson)
          }

      // ── GET /api/game/fen ───────────────────────────────────────────────────
      case GET -> Root / "api" / "game" / "fen" =>
        val fen = fenSerializer.serialize(controller.currentState.board)
        Ok(FenResponse(fen).asJson)

      // ── GET /api/game/pgn ───────────────────────────────────────────────────
      case GET -> Root / "api" / "game" / "pgn" =>
        val pgn = PgnSerializer.serialize(controller.currentState)
        Ok(PgnResponse(pgn).asJson)
    }
