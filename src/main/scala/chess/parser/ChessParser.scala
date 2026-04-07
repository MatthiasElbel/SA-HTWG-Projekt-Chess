package chess.parser

import scala.util.parsing.combinator.*
import chess.model.*

// Parses move strings into Move objects using Parser Combinators (no split() allowed)
class ChessParser extends RegexParsers:

  // [MONAD] ParseResult is a monad-like structure from parser combinators

  def file: Parser[File] =
    "[a-h]".r ^^ { s => File.valueOf(s.toUpperCase) }

  def rank: Parser[Rank] =
    "[1-8]".r ^^ { s => Rank.values(s.toInt - 1) }

  def square: Parser[Square] =
    file ~ rank ^^ { case f ~ r => Square(f, r) }

  def pieceRole: Parser[Role] =
    "[KQRBN]".r ^^ {
      case "K" => Role.King
      case "Q" => Role.Queen
      case "R" => Role.Rook
      case "B" => Role.Bishop
      case "N" => Role.Knight
    }

  def promotionPiece: Parser[Role] =
    "[QRBNqrbn]".r ^^ {
      case "Q" | "q" => Role.Queen
      case "R" | "r" => Role.Rook
      case "B" | "b" => Role.Bishop
      case "N" | "n" => Role.Knight
    }

  // Full coordinate move: e2e4 or a7a8Q
  def coordinateMove: Parser[Move] =
    square ~ square ~ opt("=" ~> promotionPiece | promotionPiece) ^^ { // [MONAD] opt = Option
      case from ~ to ~ promo => Move(from, to, promo)
    }

  // Piece move shorthand: Nf3, Qd4, etc. Returns a PieceMoveHint for disambiguation in controller
  def pieceMoveShorthand: Parser[PieceMoveHint] =
    pieceRole ~ square ^^ { case role ~ to => PieceMoveHint(role, to) }

  // Full piece move with explicit source: Nb1c3 → Move(b1, c3)
  def fullPieceMove: Parser[Move] =
    pieceRole ~ square ~ square ^^ { case _ ~ from ~ to => Move(from, to) }

  def move: Parser[Either[PieceMoveHint, Move]] =
    fullPieceMove ^^ Right.apply |
    coordinateMove ^^ Right.apply |
    pieceMoveShorthand ^^ Left.apply

  // [MONAD] - Either for parse result
  def parseInput(input: String): Either[String, Either[PieceMoveHint, Move]] =
    parseAll(move, input.trim) match
      case Success(result, _) => Right(result)
      case f: NoSuccess       => Left(s"Cannot parse '$input': ${f.msg}")

// Hint for piece moves without explicit source square (e.g. "Nf3")
case class PieceMoveHint(role: Role, to: Square)
