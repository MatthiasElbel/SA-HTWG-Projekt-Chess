package chess.model

// [MONAD] - State Monad: encapsulattions
// Allows composing board-state operations in for-comprehensions
case class GameAction[A](run: Board => (Board, A)):

  // [MONAD] - map transforms the result value, threading board state unchanged
  def map[B](f: A => B): GameAction[B] =
    GameAction { board =>
      val (b, a) = run(board)
      (b, f(a))
    }

  // [MONAD] - flatMap sequences two actions, threading board state through both
  def flatMap[B](f: A => GameAction[B]): GameAction[B] =
    GameAction { board =>
      val (b1, a) = run(board)
      f(a).run(b1)
    }

object GameAction:

  // [MONAD] - pure lifts a value into GameAction without modifying board
  def pure[A](a: A): GameAction[A] =
    GameAction(board => (board, a))

  // Returns current board as value, leaving it unchanged
  val get: GameAction[Board] =
    GameAction(board => (board, board))

  // Replaces the board state, returns Unit
  def set(newBoard: Board): GameAction[Unit] =
    GameAction(_ => (newBoard, ()))

  // [CLOSURE] - modify captures f from enclosing scope, applies it to board
  def modify(f: Board => Board): GameAction[Unit] = // [CLOSURE]
    GameAction(board => (f(board), ()))

  // [MONAD] - applies a move; advances board on success, leaves it unchanged on failure
  def applyMove(move: Move): GameAction[MoveResult[Board]] =
    GameAction { board =>
      val result: MoveResult[Board] = MoveValidator.applyMove(board, move)
      result match
        case MoveSuccess(newBoard) => (newBoard, result)
        case MoveFailure(_)        => (board, result)
    }
