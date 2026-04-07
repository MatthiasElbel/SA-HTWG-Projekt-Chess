package chess.parser.fen

import chess.model.*
import chess.parser.BoardNotationParser

// Shared FEN serialization logic — mixed into all 3 FEN parser implementations
// so serialize() is never duplicated.
trait FenSerializer extends BoardNotationParser:

  final def serialize(board: Board): String =
    val ranks    = (7 to 0 by -1).map(i => serializeRank(board, Rank.values(i))).mkString("/")
    val color    = if board.currentPlayer == Color.White then "w" else "b"
    val castling = serializeCastling(board.castlingRights)
    val ep       = board.enPassantTarget.fold("-")(_.toString) // [MONAD]
    s"$ranks $color $castling $ep ${board.halfMoveClock} ${board.fullMoveNumber}"

  private def serializeRank(board: Board, rank: Rank): String =
    File.values.foldLeft(("", 0)) { case ((acc, empties), file) =>
      board.pieceAt(Square(file, rank)) match
        case Some(p) =>
          val emptyStr = if empties > 0 then empties.toString else ""
          (acc + emptyStr + pieceToFenChar(p), 0)
        case None => (acc, empties + 1)
    } match
      case (s, 0) => s
      case (s, n) => s + n

  protected final def pieceToFenChar(piece: Piece): String =
    val c = piece.role match
      case Role.King   => 'K'
      case Role.Queen  => 'Q'
      case Role.Rook   => 'R'
      case Role.Bishop => 'B'
      case Role.Knight => 'N'
      case Role.Pawn   => 'P'
    if piece.color == Color.White then c.toString else c.toLower.toString

  protected final def fenCharToPiece(c: Char): Option[Piece] = // [MONAD]
    c match
      case 'K' => Some(Piece(Role.King,   Color.White))
      case 'Q' => Some(Piece(Role.Queen,  Color.White))
      case 'R' => Some(Piece(Role.Rook,   Color.White))
      case 'B' => Some(Piece(Role.Bishop, Color.White))
      case 'N' => Some(Piece(Role.Knight, Color.White))
      case 'P' => Some(Piece(Role.Pawn,   Color.White))
      case 'k' => Some(Piece(Role.King,   Color.Black))
      case 'q' => Some(Piece(Role.Queen,  Color.Black))
      case 'r' => Some(Piece(Role.Rook,   Color.Black))
      case 'b' => Some(Piece(Role.Bishop, Color.Black))
      case 'n' => Some(Piece(Role.Knight, Color.Black))
      case 'p' => Some(Piece(Role.Pawn,   Color.Black))
      case _   => None

  protected final def buildPiecesFromRanks(ranks: List[List[Option[Piece]]]): Map[Square, Piece] =
    ranks.zipWithIndex.flatMap { (rankPieces, rankIdx) =>
      rankPieces.zipWithIndex.flatMap { (pieceOpt, fileIdx) =>
        pieceOpt.flatMap(p => Square.fromIndices(fileIdx, 7 - rankIdx).map(_ -> p)) // [MONAD]
      }
    }.toMap

  protected final def parseCastlingRights(s: String): CastlingRights =
    CastlingRights(
      whiteKingside  = s.contains('K'),
      whiteQueenside = s.contains('Q'),
      blackKingside  = s.contains('k'),
      blackQueenside = s.contains('q')
    )

  protected final def serializeCastling(rights: CastlingRights): String =
    val s = List(
      Option.when(rights.whiteKingside)("K"),
      Option.when(rights.whiteQueenside)("Q"),
      Option.when(rights.blackKingside)("k"),
      Option.when(rights.blackQueenside)("q")
    ).flatten.mkString // [MONAD]
    if s.isEmpty then "-" else s
