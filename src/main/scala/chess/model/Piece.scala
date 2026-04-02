package chess.model

case class Piece(role: Role, color: Color):
  val symbol: String = (color, role) match
    case (Color.White, Role.King)   => "♔"
    case (Color.White, Role.Queen)  => "♕"
    case (Color.White, Role.Rook)   => "♖"
    case (Color.White, Role.Bishop) => "♗"
    case (Color.White, Role.Knight) => "♘"
    case (Color.White, Role.Pawn)   => "♙"
    case (Color.Black, Role.King)   => "♚"
    case (Color.Black, Role.Queen)  => "♛"
    case (Color.Black, Role.Rook)   => "♜"
    case (Color.Black, Role.Bishop) => "♝"
    case (Color.Black, Role.Knight) => "♞"
    case (Color.Black, Role.Pawn)   => "♟"
  val letter: Char = role match
    case Role.King   => 'K'
    case Role.Queen  => 'Q'
    case Role.Rook   => 'R'
    case Role.Bishop => 'B'
    case Role.Knight => 'N'
    case Role.Pawn   => 'P'
