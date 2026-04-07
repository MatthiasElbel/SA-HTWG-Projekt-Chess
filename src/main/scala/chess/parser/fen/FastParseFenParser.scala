package chess.parser.fen

import fastparse.*
import fastparse.NoWhitespace.*
import chess.model.*
import chess.parser.BoardNotationParser

// FEN parser using FastParse — functional, performance-focused parser combinator library.
// FEN is an External DSL; FastParse provides an Internal DSL for parser construction.
class FastParseFenParser extends FenSerializer:

  // ── Terminal parsers ──────────────────────────────────────────────────────

  private def pieceChar(implicit ctx: P[Any]): P[Option[Piece]] =
    P(CharIn("KQRBNPkqrbnp").!).map(s => fenCharToPiece(s.head)) // [MONAD]

  private def emptyCount(implicit ctx: P[Any]): P[List[Option[Piece]]] =
    P(CharIn("1-8").!).map(s => List.fill(s.toInt)(None))

  private def rankToken(implicit ctx: P[Any]): P[List[Option[Piece]]] =
    P(pieceChar.map(List(_)) | emptyCount)

  private def rankParser(implicit ctx: P[Any]): P[List[Option[Piece]]] =
    P(rankToken.rep(1)).map(_.toList.flatten)

  private def placement(implicit ctx: P[Any]): P[List[List[Option[Piece]]]] =
    P(rankParser ~ ("/" ~ rankParser).rep).map { case (r, rs) => r :: rs.toList }

  // ── Color ─────────────────────────────────────────────────────────────────

  private def activeColor(implicit ctx: P[Any]): P[Color] =
    P(CharIn("wb").!).map {
      case "w" => Color.White
      case _   => Color.Black
    }

  // ── Castling ──────────────────────────────────────────────────────────────

  private def castling(implicit ctx: P[Any]): P[CastlingRights] =
    P(("-").! | CharIn("KQkq").rep(1).!).map {
      case "-" => CastlingRights(false, false, false, false)
      case s   => parseCastlingRights(s)
    }

  // ── En passant ────────────────────────────────────────────────────────────

  private def enPassant(implicit ctx: P[Any]): P[Option[Square]] = // [MONAD]
    P(("-").! | (CharIn("a-h") ~ CharIn("1-8")).!).map {
      case "-" => None
      case s   => Square.fromString(s)
    }

  // ── Number ────────────────────────────────────────────────────────────────

  private def number(implicit ctx: P[Any]): P[Int] =
    P(CharIn("0-9").rep(1).!).map(_.toInt)

  // ── Full FEN grammar ──────────────────────────────────────────────────────

  private def fen(implicit ctx: P[Any]): P[Board] =
    P(placement ~ " " ~ activeColor ~ " " ~ castling ~ " " ~ enPassant ~ " " ~ number ~ " " ~ number ~ End)
      .map { case (pl, color, castle, ep, half, full) =>
        Board(buildPiecesFromRanks(pl), color, ep, castle, half, full)
      }

  // ── BoardNotationParser interface ─────────────────────────────────────────

  def parse(input: String): Either[String, Board] = // [MONAD]
    fastparse.parse(input.trim, fen(_)) match
      case Parsed.Success(board, _) => Right(board)
      case f: Parsed.Failure        => Left(s"FEN parse error: ${f.msg}")
