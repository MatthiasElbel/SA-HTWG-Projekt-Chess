package chess.controller

import chess.model.{GameState, Move, Square}
import chess.observer.Observer

trait Controller:
  def currentState: GameState
  def processMove(input: String): Either[String, GameState]
  def legalMovesFrom(square: Square): List[Move]
  def addObserver(o: Observer): Unit
  def reset(): Unit
