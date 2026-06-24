package chess.rest

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import chess.controller.ChessController
import chess.model.Board
import chess.parser.fen.RegexFenParser
import io.circe.parser.parse as parseJson
import org.http4s.*
import org.http4s.implicits.*
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

/** Unit tests for GameRoutes using Http4s in-memory routing (no live server).
 *
 *  Each test builds the route HttpApp, sends a Request directly via .run(),
 *  and asserts on the Response — no TCP involved.
 */
class GameRoutesUnitSpec extends AnyWordSpec with Matchers:

  private val fenParser = new RegexFenParser()

  private def freshApp: HttpApp[IO] =
    val controller = new ChessController()
    GameRoutes.routes[IO](controller).orNotFound

  private def run(app: HttpApp[IO], req: Request[IO]): Response[IO] =
    app.run(req).unsafeRunSync()

  private def bodyText(resp: Response[IO]): String =
    resp.bodyText.compile.string.unsafeRunSync()

  private def jsonBody(body: String): Request[IO] => Request[IO] =
    req => req.withBodyStream(fs2.Stream.emits(body.getBytes("UTF-8")).covary[IO])
      .withContentType(headers.`Content-Type`(MediaType.application.json))

  // ── GET /api/game/state ──────────────────────────────────────────────────

  "GameRoutes GET /api/game/state" should {

    "return 200 with a fen field" in {
      val resp = run(freshApp, Request[IO](Method.GET, uri"/api/game/state"))
      resp.status.code shouldBe 200
      val body = bodyText(resp)
      parseJson(body).toOption.flatMap(_.hcursor.get[String]("fen").toOption).isDefined shouldBe true
    }

    "return status InProgress for a fresh game" in {
      val resp   = run(freshApp, Request[IO](Method.GET, uri"/api/game/state"))
      val body   = bodyText(resp)
      val status = parseJson(body).toOption.flatMap(_.hcursor.get[String]("status").toOption)
      status shouldBe Some("InProgress")
    }

    "return an empty history for a fresh game" in {
      val resp    = run(freshApp, Request[IO](Method.GET, uri"/api/game/state"))
      val body    = bodyText(resp)
      val history = parseJson(body).toOption
        .flatMap(_.hcursor.downField("history").as[List[String]].toOption)
      history shouldBe Some(Nil)
    }
  }

  // ── POST /api/game/move ──────────────────────────────────────────────────

  "GameRoutes POST /api/game/move" should {

    "return 200 for a valid move e2e4" in {
      val app  = freshApp
      val req  = jsonBody("""{"move":"e2e4"}""")(Request[IO](Method.POST, uri"/api/game/move"))
      val resp = run(app, req)
      resp.status.code shouldBe 200
    }

    "update the FEN after a valid move" in {
      val app       = freshApp
      val initialFen = fenParser.serialize(Board.initial)
      val req  = jsonBody("""{"move":"e2e4"}""")(Request[IO](Method.POST, uri"/api/game/move"))
      val body = run(app, req).as[String].unsafeRunSync()
      val fen  = parseJson(body).toOption.flatMap(_.hcursor.get[String]("fen").toOption).getOrElse("")
      fen should not be initialFen
      fen should not be empty
    }

    "return 422 for an illegal move" in {
      val app  = freshApp
      val req  = jsonBody("""{"move":"a1a1"}""")(Request[IO](Method.POST, uri"/api/game/move"))
      val resp = run(app, req)
      resp.status.code shouldBe 422
    }

    "return 400 for a malformed JSON body" in {
      val app  = freshApp
      val req  = jsonBody("not-json")(Request[IO](Method.POST, uri"/api/game/move"))
      val resp = run(app, req)
      resp.status.code shouldBe 400
    }
  }

  // ── POST /api/game/reset ─────────────────────────────────────────────────

  "GameRoutes POST /api/game/reset" should {

    "return 200 and status InProgress" in {
      val app  = freshApp
      val req  = jsonBody("""{"move":"e2e4"}""")(Request[IO](Method.POST, uri"/api/game/move"))
      run(app, req)
      val resetReq  = Request[IO](Method.POST, uri"/api/game/reset")
      val resp      = run(app, resetReq)
      resp.status.code shouldBe 200
      val body   = bodyText(resp)
      val status = parseJson(body).toOption.flatMap(_.hcursor.get[String]("status").toOption)
      status shouldBe Some("InProgress")
    }

    "return the initial FEN after reset" in {
      val app       = freshApp
      val initialFen = fenParser.serialize(Board.initial)
      run(app, jsonBody("""{"move":"e2e4"}""")(Request[IO](Method.POST, uri"/api/game/move")))
      val body = run(app, Request[IO](Method.POST, uri"/api/game/reset")).as[String].unsafeRunSync()
      val fen  = parseJson(body).toOption.flatMap(_.hcursor.get[String]("fen").toOption).getOrElse("")
      fen shouldBe initialFen
    }
  }

  // ── POST /api/game/load-fen ──────────────────────────────────────────────

  "GameRoutes POST /api/game/load-fen" should {

    "return 200 for a valid FEN" in {
      val app = freshApp
      val fen = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
      val req = jsonBody(s"""{"fen":"$fen"}""")(Request[IO](Method.POST, uri"/api/game/load-fen"))
      run(app, req).status.code shouldBe 200
    }

    "return 400 for an invalid FEN" in {
      val app = freshApp
      val req = jsonBody("""{"fen":"not-a-fen"}""")(Request[IO](Method.POST, uri"/api/game/load-fen"))
      run(app, req).status.code shouldBe 400
    }

    "return 400 for a malformed JSON body" in {
      val app = freshApp
      val req = jsonBody("bad")(Request[IO](Method.POST, uri"/api/game/load-fen"))
      run(app, req).status.code shouldBe 400
    }
  }

  // ── GET /api/game/fen ────────────────────────────────────────────────────

  "GameRoutes GET /api/game/fen" should {

    "return 200 with a fen key" in {
      val resp = run(freshApp, Request[IO](Method.GET, uri"/api/game/fen"))
      resp.status.code shouldBe 200
      val body = bodyText(resp)
      parseJson(body).toOption.flatMap(_.hcursor.get[String]("fen").toOption).isDefined shouldBe true
    }

    "return the initial board FEN for a fresh game" in {
      val body = run(freshApp, Request[IO](Method.GET, uri"/api/game/fen")).as[String].unsafeRunSync()
      val fen  = parseJson(body).toOption.flatMap(_.hcursor.get[String]("fen").toOption).getOrElse("")
      fen shouldBe fenParser.serialize(Board.initial)
    }
  }

  // ── GET /api/game/pgn ────────────────────────────────────────────────────

  "GameRoutes GET /api/game/pgn" should {

    "return 200 with a pgn key" in {
      val resp = run(freshApp, Request[IO](Method.GET, uri"/api/game/pgn"))
      resp.status.code shouldBe 200
      val body = bodyText(resp)
      parseJson(body).toOption.flatMap(_.hcursor.get[String]("pgn").toOption).isDefined shouldBe true
    }

    "return PGN with 1. e4 e5 after two moves" in {
      val app = freshApp
      run(app, jsonBody("""{"move":"e2e4"}""")(Request[IO](Method.POST, uri"/api/game/move")))
      run(app, jsonBody("""{"move":"e7e5"}""")(Request[IO](Method.POST, uri"/api/game/move")))
      val body = run(app, Request[IO](Method.GET, uri"/api/game/pgn")).as[String].unsafeRunSync()
      val pgn  = parseJson(body).toOption.flatMap(_.hcursor.get[String]("pgn").toOption).getOrElse("")
      pgn should include("1. e4 e5")
    }
  }
