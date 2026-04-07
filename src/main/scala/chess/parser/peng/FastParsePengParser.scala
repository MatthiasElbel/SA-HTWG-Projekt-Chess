package chess.parser.peng

import fastparse.*
import fastparse.NoWhitespace.*
import chess.model.*
import chess.parser.BoardNotationParser

// PENG parser using FastParse — functional, performance-focused.
// PENG is an External DSL; FastParse provides an Internal DSL for parser construction.
class FastParsePengParser extends PengSerializer:

  // ── PENG piece token: [KQRBNP][a-h][1-8] ────────────────────────────────

  private def roleChar(implicit ctx: P[Any]): P[Role] =
    P(CharIn("KQRBNP").!).map(s => pengCharToRole(s.head).get) // safe: regex guards

  private def pengSquare(implicit ctx: P[Any]): P[Square] =
    P((CharIn("a-h") ~ CharIn("1-8")).!).map(s => Square.fromString(s).get)

  private def pengPiece(color: Color)(implicit ctx: P[Any]): P[(Square, Piece)] =
    P(roleChar ~ pengSquare).map { case (role, sq) => sq -> Piece(role, color) } // [CLOSURE]

  private def pieceList(color: Color)(implicit ctx: P[Any]): P[List[(Square, Piece)]] =
    P(pengPiece(color).rep(sep = " ")).map(_.toList) // [MONAD] rep returns Seq

  // ── Sections ─────────────────────────────────────────────────────────────

  private val sepStr = " | "

  private def whiteSection(implicit ctx: P[Any]): P[List[(Square, Piece)]] =
    P("W:" ~ pieceList(Color.White))

  private def blackSection(implicit ctx: P[Any]): P[List[(Square, Piece)]] =
    P("B:" ~ pieceList(Color.Black))

  private def turnSection(implicit ctx: P[Any]): P[Color] =
    P("t:" ~ CharIn("wb").!).map {
      case "w" => Color.White
      case _   => Color.Black
    }

  private def castlingSection(implicit ctx: P[Any]): P[CastlingRights] =
    P("c:" ~ (("-").! | CharIn("KQkq").rep(1).!)).map {
      case "-" => CastlingRights(false, false, false, false)
      case s   => parseCastlingRights(s)
    }

  private def epSection(implicit ctx: P[Any]): P[Option[Square]] = // [MONAD]
    P("e:" ~ (("-").! | (CharIn("a-h") ~ CharIn("1-8")).!)).map {
      case "-" => None
      case s   => Square.fromString(s)
    }

  private def halfSection(implicit ctx: P[Any]): P[Int] =
    P("h:" ~ CharIn("0-9").rep(1).!).map(_.toInt)

  private def fullSection(implicit ctx: P[Any]): P[Int] =
    P("f:" ~ CharIn("0-9").rep(1).!).map(_.toInt)

  // ── Full PENG grammar ──────────────────────────────────────────────────────

  private def peng(implicit ctx: P[Any]): P[Board] =
    P(whiteSection ~ sepStr ~ blackSection ~ sepStr ~
      turnSection ~ sepStr ~ castlingSection ~ sepStr ~
      epSection ~ sepStr ~ halfSection ~ sepStr ~ fullSection ~ End)
      .map { case (white, black, turn, castle, ep, half, full) =>
        buildBoard(white, black, turn, castle, ep, half, full)
      }

  // ── BoardNotationParser interface ─────────────────────────────────────────

  def parse(input: String): Either[String, Board] = // [MONAD]
    fastparse.parse(input.trim, peng(_)) match
      case Parsed.Success(board, _) => Right(board)
      case f: Parsed.Failure        => Left(s"PENG parse error: ${f.msg}")
