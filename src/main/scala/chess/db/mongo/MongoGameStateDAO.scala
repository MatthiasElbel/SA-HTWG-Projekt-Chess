package chess.db.mongo

import cats.effect.{IO, Resource}
import chess.db.{GameRecord, GameStateDAO}
import org.mongodb.scala.*
import org.mongodb.scala.model.Filters

import java.time.Instant

// DAO implementation backed by MongoDB via the reactive Scala driver.
// Documents use `_id` = game UUID and moves stored as a comma-separated string.
class MongoGameStateDAO private (collection: MongoCollection[Document]) extends GameStateDAO:

  // ── Document ↔ domain conversion ─────────────────────────────────────────────

  private def toDocument(r: GameRecord): Document =
    Document(
      "_id"       -> r.id,
      "fen"       -> r.fen,
      "moves"     -> r.moves.mkString(","),
      "status"    -> r.status,
      "pgn"       -> r.pgn,
      "createdAt" -> r.createdAt,
      "updatedAt" -> r.updatedAt
    )

  private def str(doc: Document, key: String): String =
    doc.get(key).fold("")(_.asString.getValue)

  private def lng(doc: Document, key: String): Long =
    doc.get(key).fold(0L)(_.asInt64.getValue)

  private def fromDocument(doc: Document): GameRecord =
    val movesStr = str(doc, "moves")
    GameRecord(
      id        = str(doc, "_id"),
      fen       = str(doc, "fen"),
      moves     = if movesStr.isEmpty then Nil else movesStr.split(",").toList,
      status    = str(doc, "status"),
      pgn       = str(doc, "pgn"),
      createdAt = lng(doc, "createdAt"),
      updatedAt = lng(doc, "updatedAt")
    )

  // [CLOSURE] run captures `collection` from the enclosing class instance
  private def run[A](obs: => SingleObservable[A]): IO[A] =
    IO.fromFuture(IO(obs.toFuture()))  // [MONAD]

  // ── CRUD ─────────────────────────────────────────────────────────────────────

  def create(record: GameRecord): IO[GameRecord] =
    run(collection.insertOne(toDocument(record))).map(_ => record)

  def findById(id: String): IO[Option[GameRecord]] =
    IO.fromFuture(IO(collection.find(Filters.eq("_id", id)).headOption()))
      .map(_.map(fromDocument))  // [MONAD]

  def findAll(): IO[List[GameRecord]] =
    IO.fromFuture(IO(collection.find().toFuture()))
      .map(_.toList.map(fromDocument))

  def update(id: String, record: GameRecord): IO[Option[GameRecord]] =
    val updated = record.copy(id = id, updatedAt = Instant.now().toEpochMilli)
    run(collection.replaceOne(Filters.eq("_id", id), toDocument(updated)))
      .map(r => if r.getModifiedCount > 0 then Some(updated) else None)  // [MONAD]

  def delete(id: String): IO[Boolean] =
    run(collection.deleteOne(Filters.eq("_id", id)))
      .map(_.getDeletedCount > 0)

object MongoGameStateDAO:
  // [CURRYING] Resource.make separates acquire from release logic
  def resource(uri: String): Resource[IO, MongoGameStateDAO] =
    Resource
      .make(IO(MongoClient(uri)))(client => IO(client.close()))
      .map { client =>
        val collection = client.getDatabase("chess").getCollection("games")
        new MongoGameStateDAO(collection)
      }
