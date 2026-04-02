package chess.controller

import chess.model.*
import chess.parser.{ChessParser, PieceMoveHint}
import chess.observer.Observer

class ChessController extends Controller:
  // var is the ONLY sanctioned exception per architecture spec — state container
  private var observers: List[Observer] = Nil
  private var gameState: GameState =
    GameState(Board.initial, MoveValidator.gameStatus(Board.initial), Nil)

  private val parser = new ChessParser()

  def addObserver(o: Observer): Unit =
    observers = o :: observers

  private def notifyObservers(state: GameState): Unit =
    observers.foreach(_.update(state))

  def currentState: GameState = gameState

  def legalMovesFrom(square: Square): List[Move] =
    MoveValidator.legalMovesFrom(gameState.board, square)

  // [CURRYING] - board is partially applied, input applied later
  private def resolveInput(board: Board)(input: String): Either[String, Move] = // [CURRYING]
    parser.parseInput(input).flatMap { // [MONAD]
      case Right(move) => Right(move)
      case Left(PieceMoveHint(role, to)) => disambiguate(board, role, to)
    }

  private def disambiguate(board: Board, role: Role, to: Square): Either[String, Move] = // [MONAD]
    MoveValidator.legalMoves(board).filter(m =>
      m.to == to && board.pieceAt(m.from).exists(_.role == role)
    ) match
      case Nil       => Left(s"No $role can move to $to")
      case m :: Nil  => Right(m)
      case moves     => Left(s"Ambiguous move: ${moves.map(_.from).mkString(", ")} can all move to $to — specify source square")

  // [CURRYING] - process a raw string input for the current board state
  def processMove(input: String): Either[String, GameState] = // [MONAD]
    for
      move     <- resolveInput(gameState.board)(input) // [MONAD]
      newBoard <- MoveValidator.applyMove(gameState.board, move) // [MONAD]
    yield
      val status   = MoveValidator.gameStatus(newBoard)
      val newState = GameState(newBoard, status, move :: gameState.history)
      gameState = newState
      notifyObservers(newState)
      newState

  def reset(): Unit =
    val fresh = GameState(Board.initial, GameStatus.InProgress, Nil)
    gameState = fresh
    notifyObservers(fresh)
