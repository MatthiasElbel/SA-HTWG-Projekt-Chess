package chess.parser.peng

import chess.model.*
import chess.parser.BoardNotationParser

// Shared PENG serialization logic — mixed into all 3 PENG parser implementations.
// PENG (Piece ENGlish notation) format:
//   W:Ra1 Ke1 | B:Ra8 Ke8 | t:w | c:KQkq | e:- | h:0 | f:1
trait PengSerializer extends BoardNotationParser:

  final def serialize(board: Board): String =
    val white    = piecesString(board, Color.White)
    val black    = piecesString(board, Color.Black)
    val turn     = if board.currentPlayer == Color.White then "w" else "b"
    val castling = serializeCastling(board.castlingRights)
    val ep       = board.enPassantTarget.fold("-")(_.toString) // [MONAD]
    s"W:$white | B:$black | t:$turn | c:$castling | e:$ep | h:${board.halfMoveClock} | f:${board.fullMoveNumber}"

  private def piecesString(board: Board, color: Color): String =
    board.pieces
      .filter(_._2.color == color)
      .toList
      .sortBy { case (sq, _) => (sq.rankIdx, sq.fileIdx) }   // rank asc, file asc within rank
      .map { case (sq, piece) => pengRoleChar(piece.role).toString + sq.toString }
      .mkString(" ")

  protected final def pengRoleChar(role: Role): Char = role match
    case Role.King   => 'K'
    case Role.Queen  => 'Q'
    case Role.Rook   => 'R'
    case Role.Bishop => 'B'
    case Role.Knight => 'N'
    case Role.Pawn   => 'P'

  protected final def pengCharToRole(c: Char): Option[Role] = // [MONAD]
    c match
      case 'K' => Some(Role.King)
      case 'Q' => Some(Role.Queen)
      case 'R' => Some(Role.Rook)
      case 'B' => Some(Role.Bishop)
      case 'N' => Some(Role.Knight)
      case 'P' => Some(Role.Pawn)
      case _   => None

  protected final def parsePengPieces(section: String, color: Color): Either[String, List[(Square, Piece)]] = // [MONAD]
    val tokens = section.trim.split("\\s+").toList.filter(_.nonEmpty)
    tokens.foldLeft(Right(List.empty[(Square, Piece)]): Either[String, List[(Square, Piece)]]) {
      case (Left(err), _) => Left(err)
      case (Right(acc), token) if token.length == 3 =>
        val roleOpt   = pengCharToRole(token.head)   // [MONAD]
        val squareOpt = Square.fromString(token.tail) // [MONAD]
        (roleOpt, squareOpt) match
          case (Some(role), Some(sq)) => Right(acc :+ (sq -> Piece(role, color)))
          case _                      => Left(s"Invalid PENG piece token: '$token'")
      case (_, token) => Left(s"Invalid PENG piece token: '$token'")
    }

  protected final def parseCastlingRights(s: String): CastlingRights =
    if s == "-" then CastlingRights(false, false, false, false)
    else CastlingRights(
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

  protected final def buildBoard(
    whitePieces: List[(Square, Piece)],
    blackPieces: List[(Square, Piece)],
    turn:        Color,
    castling:    CastlingRights,
    ep:          Option[Square],
    half:        Int,
    full:        Int
  ): Board =
    Board(
      pieces          = (whitePieces ++ blackPieces).toMap,
      currentPlayer   = turn,
      enPassantTarget = ep,
      castlingRights  = castling,
      halfMoveClock   = half,
      fullMoveNumber  = full
    )
