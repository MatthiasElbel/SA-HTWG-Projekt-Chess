package chess.controller

import chess.model.{GameState, Move, MoveResult, Square}
import chess.observer.Observer

trait Controller:
  def currentState: GameState
  def processMove(input: String): MoveResult[GameState]
  def legalMovesFrom(square: Square): List[Move]
  def addObserver(o: Observer): Unit
  def reset(): Unit
  def loadBoard(board: chess.model.Board): Unit
