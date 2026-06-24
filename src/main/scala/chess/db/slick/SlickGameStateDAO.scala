package chess.db.slick

import cats.effect.{IO, Resource}
import chess.db.{GameRecord, GameStateDAO}
import slick.jdbc.H2Profile.api.*

import java.time.Instant

// DAO implementation backed by Slick + H2 (in-memory).
// Switch to any Slick-supported JDBC backend by swapping the profile and JDBC URL.
class SlickGameStateDAO private (db: Database) extends GameStateDAO:

  // ── Table definition ────────────────────────────────────────────────────────

  private class GameRecordTable(tag: Tag)
      extends Table[(String, String, String, String, String, Long, Long)](tag, "GAME_RECORDS"):
    def id        = column[String]("ID", O.PrimaryKey)
    def fen       = column[String]("FEN")
    def moves     = column[String]("MOVES")      // comma-separated SAN list
    def status    = column[String]("STATUS")
    def pgn       = column[String]("PGN")
    def createdAt = column[Long]("CREATED_AT")
    def updatedAt = column[Long]("UPDATED_AT")
    def *         = (id, fen, moves, status, pgn, createdAt, updatedAt)

  private val table = TableQuery[GameRecordTable]

  // ── Tuple ↔ domain conversion ────────────────────────────────────────────────

  private def toRecord(t: (String, String, String, String, String, Long, Long)): GameRecord =
    val (id, fen, movesStr, status, pgn, createdAt, updatedAt) = t
    GameRecord(id, fen, if movesStr.isEmpty then Nil else movesStr.split(",").toList, status, pgn, createdAt, updatedAt)

  private def fromRecord(r: GameRecord): (String, String, String, String, String, Long, Long) =
    (r.id, r.fen, r.moves.mkString(","), r.status, r.pgn, r.createdAt, r.updatedAt)

  // [CLOSURE] run captures `db` from the enclosing class instance
  private def run[A](action: DBIO[A]): IO[A] =
    IO.fromFuture(IO(db.run(action)))  // [MONAD]

  private[slick] def initSchema(): IO[Unit] =
    run(table.schema.createIfNotExists)

  // ── CRUD ─────────────────────────────────────────────────────────────────────

  def create(record: GameRecord): IO[GameRecord] =
    run(table += fromRecord(record)).map(_ => record)

  def findById(id: String): IO[Option[GameRecord]] =
    run(table.filter(_.id === id).result.headOption).map(_.map(toRecord))  // [MONAD]

  def findAll(): IO[List[GameRecord]] =
    run(table.sortBy(_.createdAt.desc).result).map(_.toList.map(toRecord))

  def update(id: String, record: GameRecord): IO[Option[GameRecord]] =
    val updated = record.copy(id = id, updatedAt = Instant.now().toEpochMilli)
    run(table.filter(_.id === id).update(fromRecord(updated))).map:
      case 0 => None
      case _ => Some(updated)

  def delete(id: String): IO[Boolean] =
    run(table.filter(_.id === id).delete).map(_ > 0)

object SlickGameStateDAO:
  // [CURRYING] Resource.make separates acquire from release logic
  def resource(): Resource[IO, SlickGameStateDAO] =
    Resource
      .make(IO(Database.forURL(
        "jdbc:h2:mem:chess;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        driver = "org.h2.Driver"
      )))(db => IO(db.close()))
      .evalMap { db =>
        val dao = new SlickGameStateDAO(db)
        dao.initSchema().as(dao)
      }
