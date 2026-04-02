package chess.model

enum GameStatus:
  case InProgress, Check, Checkmate, Stalemate, Draw

  def isOver: Boolean = this match
    case Checkmate | Stalemate | Draw => true
    case _                            => false

case class GameState(board: Board, status: GameStatus, history: List[Move]):
  val isOver: Boolean = status.isOver
