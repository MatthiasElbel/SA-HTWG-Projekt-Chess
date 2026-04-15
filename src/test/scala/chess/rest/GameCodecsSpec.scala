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

/** Tests for the JSON codec contract exposed by the REST API (GameCodecs).
 *
 *  These tests verify the JSON shape (field names, value format) produced by the
 *  server and consumed by it, indirectly exercising GameCodecs En/Decoders.
 *
 *  They run against a live server on localhost:8080.
 *  All tests are skipped when the server is not reachable.
 */
class GameCodecsSpec extends AnyWordSpec with Matchers:

  private val baseUrl    = "http://localhost:8080"
  private val httpClient = HttpClient.newHttpClient()
  private val fenParser  = new RegexFenParser()

  private def serverRunning: Boolean =
    Try {
      val req = HttpRequest.newBuilder(URI.create(s"$baseUrl/api/game/state")).GET().build()
      httpClient.send(req, BodyHandlers.ofString())
    }.isSuccess

  private def get(path: String): String =
    val req = HttpRequest.newBuilder(URI.create(s"$baseUrl$path")).GET().build()
    httpClient.send(req, BodyHandlers.ofString()).body()

  private def post(path: String, body: String): HttpResponse[String] =
    val req = HttpRequest.newBuilder(URI.create(s"$baseUrl$path"))
      .header("Content-Type", "application/json")
      .POST(BodyPublishers.ofString(body))
      .build()
    httpClient.send(req, BodyHandlers.ofString())

  // ── GameState JSON encoder (via GET /api/game/state) ──────────────────────

  "GameCodecs GameState encoder" should {

    "produce a JSON object with 'fen', 'status', and 'history' keys" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      val json = parseJson(get("/api/game/state")).toOption.get
      json.hcursor.get[String]("fen").isRight shouldBe true
      json.hcursor.get[String]("status").isRight shouldBe true
      json.hcursor.downField("history").as[List[String]].isRight shouldBe true
    }

    "encode status as 'InProgress' for a fresh game" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      val json = parseJson(get("/api/game/state")).toOption.get
      json.hcursor.get[String]("status") shouldBe Right("InProgress")
    }

    "encode an empty history as an empty JSON array for a fresh game" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      val json    = parseJson(get("/api/game/state")).toOption.get
      val history = json.hcursor.downField("history").as[List[String]]
      history shouldBe Right(Nil)
    }

    "encode the FEN of the initial board correctly" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      val json        = parseJson(get("/api/game/state")).toOption.get
      val expectedFen = fenParser.serialize(Board.initial)
      json.hcursor.get[String]("fen") shouldBe Right(expectedFen)
    }

    "encode a non-empty history as a list of SAN move strings after e2e4" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      post("/api/game/move", """{"move":"e2e4"}""")
      val json    = parseJson(get("/api/game/state")).toOption.get
      val history = json.hcursor.downField("history").as[List[String]].getOrElse(Nil)
      history should not be empty
      history.head shouldBe "e4"
    }

    "encode status as 'Checkmate' after Fool's Mate" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      List("f2f3", "e7e5", "g2g4", "d8h4").foreach(m => post("/api/game/move", s"""{"move":"$m"}"""))
      val json = parseJson(get("/api/game/state")).toOption.get
      json.hcursor.get[String]("status") shouldBe Right("Checkmate")
    }
  }

  // ── MoveRequest decoder (via POST /api/game/move) ─────────────────────────

  "GameCodecs MoveRequest decoder" should {

    "accept {\"move\":\"e2e4\"} and return 200" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      val resp = post("/api/game/move", """{"move":"e2e4"}""")
      resp.statusCode() shouldBe 200
    }

    "return 400 for a body missing the 'move' field" in {
      assume(serverRunning, "REST server not running — skipping")
      val resp = post("/api/game/move", """{"foo":"bar"}""")
      resp.statusCode() should be >= 400
    }

    "return 400 for a body that is not valid JSON" in {
      assume(serverRunning, "REST server not running — skipping")
      val resp = post("/api/game/move", "not-json")
      resp.statusCode() should be >= 400
    }
  }

  // ── FenRequest decoder (via POST /api/game/load-fen) ─────────────────────

  "GameCodecs FenRequest decoder" should {

    "accept a valid {\"fen\":\"...\"} object and return 200" in {
      assume(serverRunning, "REST server not running — skipping")
      val fen  = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
      val resp = post("/api/game/load-fen", s"""{"fen":"$fen"}""")
      resp.statusCode() shouldBe 200
    }

    "return 400 for a body missing the 'fen' field" in {
      assume(serverRunning, "REST server not running — skipping")
      val resp = post("/api/game/load-fen", """{"board":"..."}""")
      resp.statusCode() should be >= 400
    }
  }

  // ── Round-trip: encode → HTTP response → parse JSON ──────────────────────

  "GameCodecs encode then decode round-trip" should {

    "re-produce equivalent FEN after state is returned from the server" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      post("/api/game/move", """{"move":"e2e4"}""")
      val json   = parseJson(get("/api/game/state")).toOption.get
      val fen    = json.hcursor.get[String]("fen").getOrElse("")
      // The FEN must be parseable by the FEN parser → round-trip
      fenParser.parse(fen).isRight shouldBe true
    }

    "preserve history length in the JSON response" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      post("/api/game/move", """{"move":"e2e4"}""")
      post("/api/game/move", """{"move":"e7e5"}""")
      val json    = parseJson(get("/api/game/state")).toOption.get
      val history = json.hcursor.downField("history").as[List[String]].getOrElse(Nil)
      history.length shouldBe 2
    }

    "preserve status in the JSON response" in {
      assume(serverRunning, "REST server not running — skipping")
      post("/api/game/reset", "{}")
      val json   = parseJson(get("/api/game/state")).toOption.get
      val status = json.hcursor.get[String]("status").getOrElse("")
      status shouldBe "InProgress"
    }
  }
