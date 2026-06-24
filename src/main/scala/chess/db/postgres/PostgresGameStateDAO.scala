package chess.db.postgres

import cats.effect.{IO, Resource}
import chess.db.{GameRecord, GameStateDAO}
import doobie.*
import doobie.implicits.*
import doobie.hikari.HikariTransactor

import java.time.Instant

// DAO implementation backed by PostgreSQL via Doobie (functional JDBC wrapper).
// Schema is created on first startup (CREATE TABLE IF NOT EXISTS).
class PostgresGameStateDAO private (xa: Transactor[IO]) extends GameStateDAO:

  // ── Tuple ↔ domain conversion ─────────────────────────────────────────────────

  private type Row = (String, String, String, String, String, Long, Long)

  private def toRecord(t: Row): GameRecord =
    val (id, fen, movesStr, status, pgn, createdAt, updatedAt) = t
    GameRecord(id, fen, if movesStr.isEmpty then Nil else movesStr.split(",").toList, status, pgn, createdAt, updatedAt)

  // ── CRUD ──────────────────────────────────────────────────────────────────────

  def create(record: GameRecord): IO[GameRecord] =
    sql"""INSERT INTO game_records (id, fen, moves, status, pgn, created_at, updated_at)
          VALUES (${record.id}, ${record.fen}, ${record.moves.mkString(",")},
                  ${record.status}, ${record.pgn}, ${record.createdAt}, ${record.updatedAt})"""
      .update.run.transact(xa).map(_ => record)

  def findById(id: String): IO[Option[GameRecord]] =  // [MONAD]
    sql"SELECT id, fen, moves, status, pgn, created_at, updated_at FROM game_records WHERE id = $id"
      .query[Row].option.transact(xa).map(_.map(toRecord))

  def findAll(): IO[List[GameRecord]] =
    sql"SELECT id, fen, moves, status, pgn, created_at, updated_at FROM game_records ORDER BY created_at DESC"
      .query[Row].to[List].transact(xa).map(_.map(toRecord))

  def update(id: String, record: GameRecord): IO[Option[GameRecord]] =
    val updated = record.copy(id = id, updatedAt = Instant.now().toEpochMilli)
    sql"""UPDATE game_records
          SET fen = ${updated.fen}, moves = ${updated.moves.mkString(",")},
              status = ${updated.status}, pgn = ${updated.pgn}, updated_at = ${updated.updatedAt}
          WHERE id = $id"""
      .update.run.transact(xa)
      .map(n => if n > 0 then Some(updated) else None)  // [MONAD]

  def delete(id: String): IO[Boolean] =
    sql"DELETE FROM game_records WHERE id = $id"
      .update.run.transact(xa).map(_ > 0)

object PostgresGameStateDAO:

  private val ddl =
    sql"""CREATE TABLE IF NOT EXISTS game_records (
      id         VARCHAR(36)  PRIMARY KEY,
      fen        TEXT         NOT NULL,
      moves      TEXT         NOT NULL DEFAULT '',
      status     VARCHAR(20)  NOT NULL,
      pgn        TEXT         NOT NULL DEFAULT '',
      created_at BIGINT       NOT NULL,
      updated_at BIGINT       NOT NULL
    )""".update.run

  private val migration =
    sql"ALTER TABLE game_records ADD COLUMN IF NOT EXISTS pgn TEXT NOT NULL DEFAULT ''".update.run

  // [CURRYING] resource takes three connection params and yields a managed DAO
  def resource(url: String, user: String, password: String): Resource[IO, PostgresGameStateDAO] =
    HikariTransactor.newHikariTransactor[IO](
      "org.postgresql.Driver",
      url,
      user,
      password,
      scala.concurrent.ExecutionContext.global
    ).evalMap { xa =>
      (ddl.transact(xa) >> migration.transact(xa)).map(_ => new PostgresGameStateDAO(xa))
    }
