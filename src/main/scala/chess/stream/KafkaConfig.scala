package chess.stream

import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.common.serialization.*
import org.apache.pekko.actor.ActorSystem
import org.apache.pekko.kafka.{ConsumerSettings, ProducerSettings}

import io.circe.*
import io.circe.generic.auto.*
import io.circe.syntax.*
import io.circe.parser.*

// ── Kafka message schemas ──────────────────────────────────────────────────

/** Every half-move (ply) published to chess.moves */
case class ChessMoveMsg(
  gameId:  String,   // unique ID per game run
  ply:     Int,      // 1-based half-move counter
  move:    String,   // UCI notation: "e2e4"
  fen:     String,   // board FEN after the move
  status:  String,   // InProgress | Check | Checkmate | Stalemate | Draw
  balance: Int       // material balance (positive = White leads)
)

/** Significant game events published to chess.game-events */
case class ChessEventMsg(
  gameId:    String,
  ply:       Int,
  eventType: String,  // Check | Checkmate | Stalemate | Draw
  move:      String,
  fen:       String
)

// ── Configuration ──────────────────────────────────────────────────────────

object KafkaConfig:

  val bootstrapServers: String =
    sys.env.getOrElse("KAFKA_BOOTSTRAP_SERVERS", "localhost:9092")

  val MOVES_TOPIC  = "chess.moves"
  val EVENTS_TOPIC = "chess.game-events"

  // [CURRYING] settings factories capture bootstrapServers from outer scope
  def producerSettings(using system: ActorSystem): ProducerSettings[String, String] =   // [CURRYING]
    ProducerSettings(system, new StringSerializer, new StringSerializer)
      .withBootstrapServers(bootstrapServers)

  def consumerSettings(groupId: String)(using system: ActorSystem): ConsumerSettings[String, String] =  // [CURRYING]
    ConsumerSettings(system, new StringDeserializer, new StringDeserializer)
      .withBootstrapServers(bootstrapServers)
      .withGroupId(groupId)
      .withProperty(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest")

  // ── Serialization ─────────────────────────────────────────────────────────

  def encodeMove(msg: ChessMoveMsg): String  = msg.asJson.noSpaces
  def encodeEvent(msg: ChessEventMsg): String = msg.asJson.noSpaces

  // [MONAD] Either: Right = decoded, Left = parse/decode error
  def decodeMove(json: String): Either[Error, ChessMoveMsg]   = decode[ChessMoveMsg](json)
  def decodeEvent(json: String): Either[Error, ChessEventMsg] = decode[ChessEventMsg](json)
