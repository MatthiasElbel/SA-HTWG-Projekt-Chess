package chess.stream

import org.apache.pekko.actor.ActorSystem
import org.apache.pekko.kafka.scaladsl.Consumer
import org.apache.pekko.kafka.{ConsumerMessage, Subscriptions}
import org.apache.pekko.stream.scaladsl.*
import org.apache.pekko.NotUsed

import scala.concurrent.duration.*
import scala.concurrent.Await
import scala.collection.concurrent.TrieMap

// ── Per-game running statistics ────────────────────────────────────────────

case class GameSummary(
  gameId:     String,
  plies:      Int    = 0,
  checks:     Int    = 0,
  peakGap:    Int    = 0,
  finalStatus: String = "?"
):
  def absorb(msg: ChessMoveMsg): GameSummary = copy(
    plies       = plies + 1,
    checks      = if msg.status == "Check" then checks + 1 else checks,
    peakGap     = math.max(peakGap, math.abs(msg.balance)),
    finalStatus = msg.status
  )
  def render: String =
    f"  game $gameId | $plies%3d plies | checks: $checks | peak gap: ±$peakGap | $finalStatus"

// ── Chess Kafka Consumer ───────────────────────────────────────────────────
//
// Two independent Consumer streams run concurrently:
//
//   chess.moves      → deserialize → update per-game stats → print summary on game end
//   chess.game-events → deserialize → print alert line immediately
//
// groupBy splits chess.moves by gameId so each game's moves are processed
// in order within a sub-stream, while multiple games interleave at the top level.

@main def runChessConsumer(): Unit =

  given system: ActorSystem = ActorSystem("chess-consumer")
  import system.dispatcher

  println(
    s"""Chess Consumer ── listening
       |  ← topic: ${KafkaConfig.MOVES_TOPIC}
       |  ← topic: ${KafkaConfig.EVENTS_TOPIC}
       |  bootstrap: ${KafkaConfig.bootstrapServers}
       |  (Ctrl-C to stop)
       |""".stripMargin
  )

  // ── Stream A: chess.moves → per-game aggregation ─────────────────────────
  //
  // groupBy(maxSubstreams, key) creates one sub-stream per gameId.
  // Each sub-stream folds moves into a GameSummary and prints when the game ends.
  //
  // [CLOSURE] GameSummary(gameId) is captured inside the sub-stream's fold

  val movesControl = Consumer
    .plainSource(
      KafkaConfig.consumerSettings("chess-move-analytics"),
      Subscriptions.topics(KafkaConfig.MOVES_TOPIC)
    )
    .map(record => KafkaConfig.decodeMove(record.value()))
    .collect { case Right(msg) => msg }                           // [MONAD] drop decode errors
    .groupBy(maxSubstreams = 128, _.gameId)
    .fold(Option.empty[GameSummary]) {                            // [MONAD] Option as accumulator seed
      case (None, msg)          => Some(GameSummary(msg.gameId).absorb(msg))
      case (Some(summary), msg) => Some(summary.absorb(msg))
    }
    .collect { case Some(summary) => summary }
    .mergeSubstreams
    .filter(s => s.finalStatus == "Checkmate" || s.finalStatus == "Stalemate" || s.finalStatus == "Draw")
    .to(Sink.foreach(s => println(s"[moves]  ${s.render}")))
    .run()

  // ── Stream B: chess.game-events → instant alerts ──────────────────────────
  //
  // No aggregation needed — print every significant event immediately.

  val eventsControl = Consumer
    .plainSource(
      KafkaConfig.consumerSettings("chess-event-alerts"),
      Subscriptions.topics(KafkaConfig.EVENTS_TOPIC)
    )
    .map(record => KafkaConfig.decodeEvent(record.value()))
    .collect { case Right(msg) => msg }                           // [MONAD]
    .map { msg =>
      val icon = msg.eventType match
        case "Check"     => "✚"
        case "Checkmate" => "✖"
        case _           => "½"
      s"[events] $icon game=${msg.gameId} ply=${msg.ply} ${msg.eventType} after ${msg.move}"
    }
    .to(Sink.foreach(println))
    .run()

  // ── Graceful shutdown ─────────────────────────────────────────────────────

  sys.addShutdownHook {
    movesControl.shutdown()
    eventsControl.shutdown()
    system.terminate()
  }

  Await.result(system.whenTerminated, Duration.Inf)
