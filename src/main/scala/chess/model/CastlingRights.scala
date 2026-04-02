package chess.model

case class CastlingRights(
  whiteKingside:  Boolean = true,
  whiteQueenside: Boolean = true,
  blackKingside:  Boolean = true,
  blackQueenside: Boolean = true
):
  def disableAll(color: Color): CastlingRights = color match
    case Color.White => copy(whiteKingside = false, whiteQueenside = false)
    case Color.Black => copy(blackKingside = false, blackQueenside = false)

  def disableKingside(color: Color): CastlingRights = color match
    case Color.White => copy(whiteKingside = false)
    case Color.Black => copy(blackKingside = false)

  def disableQueenside(color: Color): CastlingRights = color match
    case Color.White => copy(whiteQueenside = false)
    case Color.Black => copy(blackQueenside = false)

  def kingside(color: Color): Boolean = color match
    case Color.White => whiteKingside
    case Color.Black => blackKingside

  def queenside(color: Color): Boolean = color match
    case Color.White => whiteQueenside
    case Color.Black => blackQueenside
