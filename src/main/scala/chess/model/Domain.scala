package chess.model

case class Piece(role: Role, color: Color):
  val symbol: String = (color, role) match
    case (Color.White, Role.King)   => "♔"
    case (Color.White, Role.Queen)  => "♕"
    case (Color.White, Role.Rook)   => "♖"
    case (Color.White, Role.Bishop) => "♗"
    case (Color.White, Role.Knight) => "♘"
    case (Color.White, Role.Pawn)   => "♙"
    case (Color.Black, Role.King)   => "♚"
    case (Color.Black, Role.Queen)  => "♛"
    case (Color.Black, Role.Rook)   => "♜"
    case (Color.Black, Role.Bishop) => "♝"
    case (Color.Black, Role.Knight) => "♞"
    case (Color.Black, Role.Pawn)   => "♟"
  val letter: Char = role match
    case Role.King   => 'K'
    case Role.Queen  => 'Q'
    case Role.Rook   => 'R'
    case Role.Bishop => 'B'
    case Role.Knight => 'N'
    case Role.Pawn   => 'P'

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
        file <- File.values.find(_.toString.equalsIgnoreCase(str.take(1)))
        rankNum <- str.drop(1).take(1).toIntOption
        rank <- Rank.values.find(_.ordinal == rankNum - 1)
      yield Square(file, rank)
    }

case class Move(from: Square, to: Square, promotion: Option[Role] = None):
  override def toString: String =
    val promStr = promotion.map {
      case Role.Queen  => "Q"
      case Role.Rook   => "R"
      case Role.Bishop => "B"
      case Role.Knight => "N"
      case _           => ""
    }.getOrElse("") // [MONAD]
    s"$from$to$promStr"

case class CastlingRights(
  whiteKingside: Boolean = true,
  whiteQueenside: Boolean = true,
  blackKingside: Boolean = true,
  blackQueenside: Boolean = true
):
  def disableAll(color: Color): CastlingRights = color match
    case Color.White => copy(whiteKingside = false, whiteQueenside = false)
    case Color.Black => copy(blackKingside = false, blackQueenside = false)

  def disableKingside(color: Color): CastlingRights = color match
    case Color.White => copy(whiteKingside = false)
    case Color.Black => copy(blackKingside = false)

  def disableQueenside(color: Color): CastlingRights = color match
    case Color.White => copy(whiteQueenside = false)
    case Color.Black => copy(blackQueenside = false)

  def kingside(color: Color): Boolean = color match
    case Color.White => whiteKingside
    case Color.Black => blackKingside

  def queenside(color: Color): Boolean = color match
    case Color.White => whiteQueenside
    case Color.Black => blackQueenside

enum GameStatus:
  case InProgress, Check, Checkmate, Stalemate, Draw

  def isOver: Boolean = this match
    case Checkmate | Stalemate | Draw => true
    case _                            => false

case class Board(
  pieces: Map[Square, Piece],
  currentPlayer: Color,
  enPassantTarget: Option[Square],
  castlingRights: CastlingRights,
  halfMoveClock: Int,
  fullMoveNumber: Int
):
  // [MONAD] - Option for safe piece lookup
  def pieceAt(square: Square): Option[Piece] = pieces.get(square)
  def isOccupied(square: Square): Boolean = pieces.contains(square)
  def isOccupiedBy(square: Square, color: Color): Boolean =
    pieces.get(square).exists(_.color == color) // [MONAD]
  def isEnemy(square: Square, color: Color): Boolean =
    pieces.get(square).exists(_.color != color) // [MONAD]

object Board:
  val initial: Board =
    Board(
      pieces = buildInitialPieces,
      currentPlayer = Color.White,
      enPassantTarget = None,
      castlingRights = CastlingRights(),
      halfMoveClock = 0,
      fullMoveNumber = 1
    )

  private def buildInitialPieces: Map[Square, Piece] =
    val backRank = List(Role.Rook, Role.Knight, Role.Bishop, Role.Queen,
                        Role.King, Role.Bishop, Role.Knight, Role.Rook)
    val whitePawns   = File.values.toList.map(f => Square(f, Rank.R2) -> Piece(Role.Pawn, Color.White))
    val blackPawns   = File.values.toList.map(f => Square(f, Rank.R7) -> Piece(Role.Pawn, Color.Black))
    val whiteOfficers = backRank.zipWithIndex.map((r, i) => Square(File.values(i), Rank.R1) -> Piece(r, Color.White))
    val blackOfficers = backRank.zipWithIndex.map((r, i) => Square(File.values(i), Rank.R8) -> Piece(r, Color.Black))
    (whitePawns ++ blackPawns ++ whiteOfficers ++ blackOfficers).toMap

case class GameState(board: Board, status: GameStatus, history: List[Move]):
  val isOver: Boolean = status.isOver
