package chess.parser.peng

import scala.util.parsing.combinator.*
import chess.model.*
import chess.parser.BoardNotationParser

// PENG parser using Scala Parser Combinators (Internal DSL for parser construction).
// PENG is an External DSL: "W:Ra1 Ke1 | B:Ra8 Ke8 | t:w | c:KQkq | e:- | h:0 | f:1"
class CombinatorPengParser extends RegexParsers with PengSerializer:

  override val skipWhitespace = false   // handle whitespace explicitly

  // ── PENG piece token: [KQRBNP] + file[a-h] + rank[1-8] ──────────────────

  private def roleChar: Parser[Role] =
    "[KQRBNP]".r ^^ (s => pengCharToRole(s.head).get) // safe: regex guarantees valid char

  private def pengSquare: Parser[Square] =
    "[a-h][1-8]".r ^^ (s => Square.fromString(s).get) // safe: regex guarantees valid

  private def pengPiece(color: Color): Parser[(Square, Piece)] =
    roleChar ~ pengSquare ^^ { case role ~ sq => sq -> Piece(role, color) }

  private def pieces(color: Color): Parser[List[(Square, Piece)]] =
    repsep(pengPiece(color), " ")

  // ── Sections ──────────────────────────────────────────────────────────────

  private val sep = " | "

  private def whiteSection: Parser[List[(Square, Piece)]] =
    "W:" ~> pieces(Color.White)

  private def blackSection: Parser[List[(Square, Piece)]] =
    "B:" ~> pieces(Color.Black)

  private def turnSection: Parser[Color] =
    "t:" ~> ("w" ^^^ Color.White | "b" ^^^ Color.Black)

  private def castlingSection: Parser[CastlingRights] =
    "c:" ~> ("-" ^^^ CastlingRights(false, false, false, false) | "[KQkq]+".r ^^ parseCastlingRights)

  private def epSection: Parser[Option[Square]] = // [MONAD]
    "e:" ~> ("-" ^^^ None | "[a-h][1-8]".r ^^ (s => Square.fromString(s)))

  private def halfSection:  Parser[Int] = "h:" ~> "\\d+".r ^^ (_.toInt)
  private def fullSection:  Parser[Int] = "f:" ~> "\\d+".r ^^ (_.toInt)

  // ── Full PENG grammar ──────────────────────────────────────────────────────

  private def peng: Parser[Board] =
    whiteSection ~ (sep ~> blackSection) ~
    (sep ~> turnSection) ~ (sep ~> castlingSection) ~
    (sep ~> epSection) ~ (sep ~> halfSection) ~ (sep ~> fullSection) ^^ {
      case white ~ black ~ turn ~ castle ~ ep ~ half ~ full =>
        buildBoard(white, black, turn, castle, ep, half, full)
    }

  // ── BoardNotationParser interface ─────────────────────────────────────────

  def parse(input: String): Either[String, Board] = // [MONAD]
    parseAll(peng, input.trim) match
      case Success(board, _) => Right(board)
      case f: NoSuccess      => Left(s"PENG parse error: ${f.msg}")
