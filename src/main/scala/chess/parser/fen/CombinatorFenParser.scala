package chess.parser.fen

import scala.util.parsing.combinator.*
import chess.model.*
import chess.parser.BoardNotationParser

// FEN parser using Scala Parser Combinators (Internal DSL for parser construction).
// FEN is an External DSL: "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
class CombinatorFenParser extends RegexParsers with FenSerializer:

  // No automatic whitespace skipping — FEN fields are separated by explicit spaces
  // to prevent 'b' (black) being parsed greedily as a Bishop piece token.
  override val skipWhitespace = false

  private def sp: Parser[String] = " "

  // ── Terminal parsers ──────────────────────────────────────────────────────

  private def fenPieceChar: Parser[Option[Piece]] =
    "[KQRBNPkqrbnp]".r ^^ (s => fenCharToPiece(s.head)) // [MONAD]

  private def emptySquares: Parser[List[Option[Piece]]] =
    "[1-8]".r ^^ (s => List.fill(s.toInt)(None))

  // ── Rank = sequence of piece-or-empty tokens (no whitespace inside rank) ──

  private def rankToken: Parser[List[Option[Piece]]] =
    fenPieceChar ^^ (p => List(p)) | emptySquares

  private def rankParser: Parser[List[Option[Piece]]] =
    rep1(rankToken) ^^ (_.flatten)

  // ── All 8 ranks separated by '/' (rank 8 first) ──────────────────────────

  private def placement: Parser[List[List[Option[Piece]]]] =
    rankParser ~ rep("/" ~> rankParser) ^^ { case r ~ rs => r :: rs }

  // ── Active color ──────────────────────────────────────────────────────────

  private def activeColor: Parser[Color] =
    "w" ^^^ Color.White | "b" ^^^ Color.Black

  // ── Castling rights ───────────────────────────────────────────────────────

  private def castling: Parser[CastlingRights] =
    "-" ^^^ CastlingRights(false, false, false, false) |
    "[KQkq]+".r ^^ parseCastlingRights

  // ── En passant ────────────────────────────────────────────────────────────

  private def enPassant: Parser[Option[Square]] = // [MONAD]
    "-" ^^^ None |
    "[a-h][1-8]".r ^^ (s => Square.fromString(s))

  // ── Clocks ───────────────────────────────────────────────────────────────

  private def number: Parser[Int] = "\\d+".r ^^ (_.toInt)

  // ── Full FEN grammar — spaces between fields are explicit ─────────────────

  private def fen: Parser[Board] =
    placement ~ sp ~ activeColor ~ sp ~ castling ~ sp ~ enPassant ~ sp ~ number ~ sp ~ number ^^ {
      case pl ~ _ ~ color ~ _ ~ castle ~ _ ~ ep ~ _ ~ half ~ _ ~ full =>
        Board(buildPiecesFromRanks(pl), color, ep, castle, half, full)
    }

  // ── BoardNotationParser interface ─────────────────────────────────────────

  def parse(input: String): Either[String, Board] = // [MONAD]
    parseAll(fen, input.trim) match
      case Success(board, _) => Right(board)
      case f: NoSuccess      => Left(s"FEN parse error: ${f.msg}")
