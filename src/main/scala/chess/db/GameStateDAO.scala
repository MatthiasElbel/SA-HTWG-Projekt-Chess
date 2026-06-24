package chess.db

import cats.effect.IO

// DAO interface: all implementations (Slick/MongoDB/Postgres) satisfy this contract.
// [MONAD] IO wraps every DB operation for referential transparency and composability.
trait GameStateDAO:
  def create(record: GameRecord): IO[GameRecord]               // INSERT
  def findById(id: String): IO[Option[GameRecord]]             // SELECT by PK [MONAD]
  def findAll(): IO[List[GameRecord]]                           // SELECT *
  def update(id: String, record: GameRecord): IO[Option[GameRecord]] // UPDATE
  def delete(id: String): IO[Boolean]                          // DELETE
