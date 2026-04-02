package chess.model

case class Board(
  pieces:          Map[Square, Piece],
  currentPlayer:   Color,
  enPassantTarget: Option[Square],
  castlingRights:  CastlingRights,
  halfMoveClock:   Int,
  fullMoveNumber:  Int
):
  // [MONAD] - Option for safe piece lookup
  def pieceAt(square: Square): Option[Piece]            = pieces.get(square)
  def isOccupied(square: Square): Boolean               = pieces.contains(square)
  def isOccupiedBy(square: Square, color: Color): Boolean =
    pieces.get(square).exists(_.color == color) // [MONAD]
  def isEnemy(square: Square, color: Color): Boolean    =
    pieces.get(square).exists(_.color != color) // [MONAD]

object Board:
  val initial: Board =
    Board(
      pieces          = buildInitialPieces,
      currentPlayer   = Color.White,
      enPassantTarget = None,
      castlingRights  = CastlingRights(),
      halfMoveClock   = 0,
      fullMoveNumber  = 1
    )

  private def buildInitialPieces: Map[Square, Piece] =
    val backRank = List(Role.Rook, Role.Knight, Role.Bishop, Role.Queen,
                        Role.King, Role.Bishop, Role.Knight, Role.Rook)
    val whitePawns    = File.values.toList.map(f => Square(f, Rank.R2) -> Piece(Role.Pawn, Color.White))
    val blackPawns    = File.values.toList.map(f => Square(f, Rank.R7) -> Piece(Role.Pawn, Color.Black))
    val whiteOfficers = backRank.zipWithIndex.map((r, i) => Square(File.values(i), Rank.R1) -> Piece(r, Color.White))
    val blackOfficers = backRank.zipWithIndex.map((r, i) => Square(File.values(i), Rank.R8) -> Piece(r, Color.Black))
    (whitePawns ++ blackPawns ++ whiteOfficers ++ blackOfficers).toMap
