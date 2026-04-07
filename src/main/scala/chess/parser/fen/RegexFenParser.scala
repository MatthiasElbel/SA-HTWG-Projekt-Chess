package chess.parser.fen

import scala.util.matching.Regex
import chess.model.*
import chess.parser.BoardNotationParser

// FEN parser using plain Scala Regex — no external library, minimal approach.
// FEN is an External DSL parsed via scala.util.matching.Regex pattern matching.
class RegexFenParser extends FenSerializer:

  private val FenPattern: Regex =
    """^([rnbqkpRNBQKP1-8/]+)\s+([wb])\s+([KQkq]+|-)\s+(-|[a-h][1-8])\s+(\d+)\s+(\d+)$""".r

  def parse(input: String): Either[String, Board] = // [MONAD]
    input.trim match
      case FenPattern(placement, color, castling, ep, half, full) =>
        parsePlacement(placement).map { pieces =>
          Board(
            pieces          = pieces,
            currentPlayer   = if color == "w" then Color.White else Color.Black,
            enPassantTarget = if ep == "-" then None else Square.fromString(ep), // [MONAD]
            castlingRights  = parseCastlingRights(castling),
            halfMoveClock   = half.toInt,
            fullMoveNumber  = full.toInt
          )
        }
      case _ => Left(s"Invalid FEN format: '${input.trim}'")

  // ── Piece placement: "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR" ──────

  private def parsePlacement(placement: String): Either[String, Map[Square, Piece]] = // [MONAD]
    val ranks = placement.split('/').toList
    if ranks.length != 8 then Left(s"FEN must have 8 ranks, got ${ranks.length}")
    else
      val pairs = ranks.zipWithIndex.flatMap { (rankStr, rankIdx) =>
        parseRank(rankStr, 7 - rankIdx)
      }
      Right(pairs.toMap)

  private def parseRank(rankStr: String, rankIdx: Int): List[(Square, Piece)] =
    rankStr.foldLeft((List.empty[(Square, Piece)], 0)) { case ((acc, fileIdx), ch) =>
      if ch.isDigit then (acc, fileIdx + ch.asDigit)
      else
        val entry = for
          piece  <- fenCharToPiece(ch)           // [MONAD]
          square <- Square.fromIndices(fileIdx, rankIdx)  // [MONAD]
        yield square -> piece
        (acc ++ entry.toList, fileIdx + 1)
    }._1
