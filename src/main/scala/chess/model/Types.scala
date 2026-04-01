package chess.model

enum Color:
  case White, Black

  def opposite: Color = this match
    case White => Black
    case Black => White

enum Role:
  case King, Queen, Rook, Bishop, Knight, Pawn

enum File:
  case A, B, C, D, E, F, G, H

enum Rank:
  case R1, R2, R3, R4, R5, R6, R7, R8
