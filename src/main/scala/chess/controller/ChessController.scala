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
  private def resolveInput(board: Board)(input: String): MoveResult[Move] = // [CURRYING]
    parser.parseInput(input) match // [MONAD]
      case Left(_)                            => MoveFailure(ParseError(input))
      case Right(Right(move))                 => MoveSuccess(move)
      case Right(Left(PieceMoveHint(role, to))) => disambiguate(board, role, to)

  private def disambiguate(board: Board, role: Role, to: Square): MoveResult[Move] = // [MONAD]
    MoveValidator.legalMoves(board).filter(m =>
      m.to == to && board.pieceAt(m.from).exists(_.role == role)
    ) match
      case Nil       => MoveFailure(IllegalMove(Move(to, to)))
      case m :: Nil  => MoveSuccess(m)
      case moves     => MoveFailure(AmbiguousMove(moves))

  // [CURRYING] - process a raw string input for the current board state
  def processMove(input: String): MoveResult[GameState] = // [MONAD]
    if gameState.isOver then MoveFailure(ParseError(s"Game is already over"))
    else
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

  def loadBoard(board: Board): Unit =
    val status = MoveValidator.gameStatus(board)
    val loaded = GameState(board, status, Nil)
    gameState = loaded
    notifyObservers(loaded)
