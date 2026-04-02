package chess.model

case class Move(from: Square, to: Square, promotion: Option[Role] = None):
  override def toString: String =
    val promStr = promotion.map {
      case Role.Queen  => "Q"
      case Role.Rook   => "R"
      case Role.Bishop => "B"
      case Role.Knight => "N"
      case _           => ""
    }.getOrElse("") // [MONAD]
    s"$from$to$promStr"
