package chess.stream

import org.apache.kafka.clients.producer.ProducerRecord
import org.apache.pekko.actor.ActorSystem
import org.apache.pekko.kafka.scaladsl.Producer
import org.apache.pekko.stream.scaladsl.*
import org.apache.pekko.NotUsed

import scala.concurrent.{Await, Future}
import scala.concurrent.duration.*
import java.util.UUID

// ── Chess Kafka Producer ────────────────────────────────────────────────────
//
// Pipeline:
//
//   randomGameSource          Source[String]           — UCI move strings
//       ↓ parseFlow           Flow[String, ParsedMove] — chess DSL parser
//       ↓ applyMoveFlow       Flow[ParsedMove, (ParsedMove, GameState)]
//       ↓ enrichFlow          Flow[…, MoveEvent]       — ply, color, FEN, balance
//       ↓ broadcast           each MoveEvent goes to TWO sinks in parallel:
//             ├─ all moves  → chess.moves    (every ply)
//             └─ events     → chess.game-events (only Check / Checkmate / etc.)
//
// Topics are auto-created by Kafka (KAFKA_CFG_AUTO_CREATE_TOPICS_ENABLE=true).

@main def runChessProducer(): Unit =

  given system: ActorSystem = ActorSystem("chess-producer")
  import system.dispatcher

  val gameId = UUID.randomUUID().toString.take(8)
  println(
    s"""Chess Producer ── gameId=$gameId
       |  → topic: ${KafkaConfig.MOVES_TOPIC}
       |  → topic: ${KafkaConfig.EVENTS_TOPIC}
       |  bootstrap: ${KafkaConfig.bootstrapServers}
       |""".stripMargin
  )

  // ── Build the upstream pipeline once ────────────────────────────────────

  // Run many games back-to-back; each game terminates on its own via unfold
  val moveStream: Source[MoveEvent, NotUsed] =
    Source
      .repeat(())
      .flatMapConcat(_ =>
        ChessMoveStream.randomGameSource
          .via(ChessMoveStream.parseFlow)
          .via(ChessMoveStream.applyMoveFlow)
          .via(ChessMoveStream.enrichFlow)
      )
      .take(500)  // limit for demo; remove for continuous production

  // ── Sink 1: every move → chess.moves ─────────────────────────────────────

  val movesSink: Sink[MoveEvent, Future[_]] =
    Flow[MoveEvent]
      .map { event =>
        val msg = ChessMoveMsg(
          gameId  = gameId,
          ply     = event.ply,
          move    = event.raw,
          fen     = event.state.fen,
          status  = event.state.status.toString,
          balance = event.balance
        )
        new ProducerRecord[String, String](
          KafkaConfig.MOVES_TOPIC,
          gameId,                       // partition key
          KafkaConfig.encodeMove(msg)
        )
      }
      .toMat(Producer.plainSink(KafkaConfig.producerSettings))(Keep.right)

  // ── Sink 2: notable events only → chess.game-events ──────────────────────

  val eventsSink: Sink[MoveEvent, Future[_]] =
    Flow[MoveEvent]
      .filter(e => e.line.contains("✚") || e.line.contains("✖") || e.line.contains("½"))
      .map { event =>
        val msg = ChessEventMsg(
          gameId    = gameId,
          ply       = event.ply,
          eventType = event.state.status.toString,
          move      = event.raw,
          fen       = event.state.fen
        )
        new ProducerRecord[String, String](
          KafkaConfig.EVENTS_TOPIC,
          gameId,
          KafkaConfig.encodeEvent(msg)
        )
      }
      .toMat(Producer.plainSink(KafkaConfig.producerSettings))(Keep.right)

  // ── Broadcast into both sinks in parallel ────────────────────────────────
  //
  // alsoTo runs movesSink and eventsSink concurrently on the same stream.
  // Both sinks must complete before the Future resolves.

  val done: Future[_] =
    moveStream
      .alsoTo(eventsSink)
      .runWith(movesSink)

  done.onComplete { result =>
    println(s"\nProducer done — $result")
    system.terminate()
  }

  Await.result(system.whenTerminated, 5.minutes)
