package chess.perf

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import scala.concurrent.duration._

class ChessSimulation extends Simulation {

  val httpProtocol = http
    .baseUrl(System.getProperty("baseUrl", "http://localhost:8080"))
    .acceptHeader("application/json")
    .contentTypeHeader("application/json")

  val initialFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

  // ── Scenario A: read-heavy — poll game state ─────────────────────────────
  val pollState = scenario("Poll Game State")
    .exec(
      http("GET /api/game/state")
        .get("/api/game/state")
        .check(status.is(200))
        .check(jsonPath("$.fen").exists)
    )

  // ── Scenario B: CRUD game records ────────────────────────────────────────
  val crudRecords = scenario("CRUD Game Records")
    .exec(
      http("POST /api/games")
        .post("/api/games")
        .body(StringBody(s"""{"fen":"$initialFen","moves":[],"status":"InProgress","pgn":""}"""))
        .check(status.is(201))
        .check(jsonPath("$.id").saveAs("recordId"))
    )
    .pause(50.milliseconds)
    .exec(
      http("GET /api/games/:id")
        .get("/api/games/#{recordId}")
        .check(status.is(200))
        .check(jsonPath("$.id").is("#{recordId}"))
    )
    .pause(50.milliseconds)
    .exec(
      http("GET /api/games (list)")
        .get("/api/games")
        .check(status.is(200))
    )
    .pause(50.milliseconds)
    .exec(
      http("DELETE /api/games/:id")
        .delete("/api/games/#{recordId}")
        .check(status.is(204))
    )

  setUp(
    pollState
      .inject(rampUsers(30).during(30.seconds))
      .protocols(httpProtocol),
    crudRecords
      .inject(rampUsers(20).during(30.seconds))
      .protocols(httpProtocol)
  ).assertions(
    global.responseTime.percentile(95).lt(300),
    global.failedRequests.percent.lt(1)
  )
}
