package chess.rest

import chess.model.Board
import chess.parser.fen.RegexFenParser
import io.circe.parser.parse as parseJson
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers
import org.scalatest.Assertions.assume
import java.net.URI
import java.net.http.{HttpClient, HttpRequest, HttpResponse}
import java.net.http.HttpRequest.BodyPublishers
import java.net.http.HttpResponse.BodyHandlers
import scala.util.Try

/** Integration tests for the Http4s REST API.
 *
 *  These tests run against a live server on localhost:8080.
 *  All tests are skipped automatically (via assume) when the server is not reachable.
 *  Start the server with `sbt rest/run` (or `sbt run` once the multi-module build exists).
 *
 *  Endpoints under test:
 *    GET  /api/game/state
 *    POST /api/game/move     body: {"move":"e2e4"}
 *    POST /api/game/reset
 *    POST /api/game/load-fen body: {"fen":"..."}
 *    GET  /api/game/fen
 *    GET  /api/game/pgn
 */
class GameRoutesSpec extends AnyWordSpec with Matchers:

  private val baseUrl    = "http://localhost:8080"
  private val httpClient = HttpClient.newHttpClient()
  private val fenParser  = new RegexFenParser()

  /** Returns true when the server answers within the connect timeout. */
  private def serverRunning: Boolean =
    Try {
      val req = HttpRequest.newBuilder(URI.create(s"$baseUrl/api/game/state")).GET().build()
      httpClient.send(req, BodyHandlers.ofString())
    }.isSuccess

  private def get(path: String): HttpResponse[String] =
    val req = HttpRequest.newBuilder(URI.create(s"$baseUrl$path")).GET().build()
    httpClient.send(req, BodyHandlers.ofString())

  private def post(path: String, json: String): HttpResponse[String] =
    val req = HttpRequest.newBuilder(URI.create(s"$baseUrl$path"))
      .header("Content-Type", "application/json")
      .POST(BodyPublishers.ofString(json))
      .build()
    httpClient.send(req, BodyHandlers.ofString())

  // ── GET /api/game/state ────────────────────────────────────────────────────

  "GameRoutes GET /api/game/state" should {

    "return 200 with JSON body containing 'fen' field" in {
      assume(serverRunning, "REST server not running — skipping")
      val resp = get("/api/game/state")
      resp.statusCode() shouldBe 200
      parseJson(resp.body()).toOption.flatMap(_.hcursor.get[String]("fen").toOption).isDefined shouldBe true
    }

    "return JSON with status 'InProgress' for a fresh game" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      val resp   = get("/api/game/state")
      val status = parseJson(resp.body()).toOption.flatMap(_.hcursor.get[String]("status").toOption)
      status shouldBe Some("InProgress")
    }

    "return JSON with empty history for a fresh game" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      val resp    = get("/api/game/state")
      val history = parseJson(resp.body()).toOption
        .flatMap(_.hcursor.downField("history").as[List[String]].toOption)
      history shouldBe Some(Nil)
    }
  }

  // ── POST /api/game/move ────────────────────────────────────────────────────

  "GameRoutes POST /api/game/move" should {

    "return 200 for a valid move 'e2e4'" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      val resp = post("/api/game/move", """{"move":"e2e4"}""")
      resp.statusCode() shouldBe 200
    }

    "return updated FEN in the response body after a valid move" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      val initialFen = fenParser.serialize(Board.initial)
      val resp       = post("/api/game/move", """{"move":"e2e4"}""")
      val newFen     = parseJson(resp.body()).toOption.flatMap(_.hcursor.get[String]("fen").toOption).getOrElse("")
      newFen should not be initialFen
      newFen should not be empty
    }

    "return 422 for an illegal move string" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      val resp = post("/api/game/move", """{"move":"a1a1"}""")
      resp.statusCode() shouldBe 422
    }

    "return 400 for a request body that is not valid JSON" in {
      assume(serverRunning, "REST server not running — skipping")
      val resp = post("/api/game/move", "not-json")
      resp.statusCode() should be >= 400
    }
  }

  // ── POST /api/game/reset ───────────────────────────────────────────────────

  "GameRoutes POST /api/game/reset" should {

    "return 200 and status 'InProgress' after reset" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/move", """{"move":"e2e4"}""")
      val resp   = post("/api/game/reset", "{}")
      resp.statusCode() shouldBe 200
      val status = parseJson(resp.body()).toOption.flatMap(_.hcursor.get[String]("status").toOption)
      status shouldBe Some("InProgress")
    }

    "return FEN equal to Board.initial FEN after reset" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/move", """{"move":"e2e4"}""")
      val resp   = post("/api/game/reset", "{}")
      val fen    = parseJson(resp.body()).toOption.flatMap(_.hcursor.get[String]("fen").toOption).getOrElse("")
      fen shouldBe fenParser.serialize(Board.initial)
    }
  }

  // ── POST /api/game/load-fen ────────────────────────────────────────────────

  "GameRoutes POST /api/game/load-fen" should {

    "return 200 when loading a valid FEN" in {
      assume(serverRunning, "REST server not running — skipping")
      val fen  = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
      val resp = post("/api/game/load-fen", s"""{"fen":"$fen"}""")
      resp.statusCode() shouldBe 200
    }

    "return 400 when loading an invalid FEN" in {
      assume(serverRunning, "REST server not running — skipping")
      val resp = post("/api/game/load-fen", """{"fen":"not-valid-fen"}""")
      resp.statusCode() shouldBe 400
    }
  }

  // ── GET /api/game/fen ─────────────────────────────────────────────────────

  "GameRoutes GET /api/game/fen" should {

    "return 200 with a JSON object containing the 'fen' key" in {
      assume(serverRunning, "REST server not running — skipping")
      val resp = get("/api/game/fen")
      resp.statusCode() shouldBe 200
      parseJson(resp.body()).toOption.flatMap(_.hcursor.get[String]("fen").toOption).isDefined shouldBe true
    }

    "return the initial board FEN for a fresh game" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      val resp = get("/api/game/fen")
      val fen  = parseJson(resp.body()).toOption.flatMap(_.hcursor.get[String]("fen").toOption).getOrElse("")
      fen shouldBe fenParser.serialize(Board.initial)
    }
  }

  // ── GET /api/game/pgn ─────────────────────────────────────────────────────

  "GameRoutes GET /api/game/pgn" should {

    "return 200 with a JSON object containing the 'pgn' key" in {
      assume(serverRunning, "REST server not running — skipping")
      val resp = get("/api/game/pgn")
      resp.statusCode() shouldBe 200
      parseJson(resp.body()).toOption.flatMap(_.hcursor.get[String]("pgn").toOption).isDefined shouldBe true
    }

    "return PGN containing '1. e4 e5' after two moves" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      post("/api/game/move", """{"move":"e2e4"}""")
      post("/api/game/move", """{"move":"e7e5"}""")
      val resp = get("/api/game/pgn")
      val pgn  = parseJson(resp.body()).toOption.flatMap(_.hcursor.get[String]("pgn").toOption).getOrElse("")
      pgn should include ("1. e4 e5")
    }
  }

  // ── CORS ──────────────────────────────────────────────────────────────────

  "GameRoutes CORS" should {

    "include Access-Control-Allow-Origin header in the GET /api/game/state response" in {
      assume(serverRunning, "REST server not running — skipping")
      val resp    = get("/api/game/state")
      val headers = resp.headers().map().keySet()
      headers should contain ("access-control-allow-origin")
    }
  }
