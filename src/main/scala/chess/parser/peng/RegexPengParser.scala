package chess.parser.peng

import scala.util.matching.Regex
import chess.model.*
import chess.parser.BoardNotationParser

// PENG parser using plain Scala Regex — no external library, minimal approach.
// PENG is an External DSL parsed via scala.util.matching.Regex pattern matching.
class RegexPengParser extends PengSerializer:

  private val SectionPattern: Regex =
    """^W:(.*?) \| B:(.*?) \| t:([wb]) \| c:([KQkq]+|-) \| e:(-|[a-h][1-8]) \| h:(\d+) \| f:(\d+)$""".r

  def parse(input: String): Either[String, Board] = // [MONAD]
    input.trim match
      case SectionPattern(wStr, bStr, turn, castling, ep, half, full) =>
        for
          white <- parsePengPieces(wStr, Color.White)   // [MONAD]
          black <- parsePengPieces(bStr, Color.Black)   // [MONAD]
        yield buildBoard(
          whitePieces = white,
          blackPieces = black,
          turn        = if turn == "w" then Color.White else Color.Black,
          castling    = parseCastlingRights(castling),
          ep          = if ep == "-" then None else Square.fromString(ep), // [MONAD]
          half        = half.toInt,
          full        = full.toInt
        )
      case _ => Left(s"Invalid PENG format: '${input.trim}'")
