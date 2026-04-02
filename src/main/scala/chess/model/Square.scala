package chess.model

case class Square(file: File, rank: Rank):
  val fileIdx: Int = file.ordinal
  val rankIdx: Int = rank.ordinal
  override def toString: String = s"${file.toString.toLowerCase}${rankIdx + 1}"

object Square:
  // [MONAD] - Option for safe index-based construction
  def fromIndices(fileIdx: Int, rankIdx: Int): Option[Square] =
    for
      f <- File.values.find(_.ordinal == fileIdx)
      r <- Rank.values.find(_.ordinal == rankIdx)
    yield Square(f, r)

  def fromString(s: String): Option[Square] = // [MONAD]
    Option(s).filter(_.length >= 2).flatMap { str =>
      for
        file     <- File.values.find(_.toString.equalsIgnoreCase(str.take(1)))
        rankNum  <- str.drop(1).take(1).toIntOption
        rank     <- Rank.values.find(_.ordinal == rankNum - 1)
      yield Square(file, rank)
    }
