package chess.model

object MoveValidator:

  // [MONAD] - MoveResult for move validation, replaces Either[String, Board]
  def applyMove(board: Board, move: Move): MoveResult[Board] =
    legalMoves(board).find(_ == move) match
      case Some(_) => MoveSuccess(executeMove(board, move))
      case None    => MoveFailure(IllegalMove(move))

  def legalMoves(board: Board): List[Move] =
    pseudoLegalMoves(board).filterNot(move => isInCheckAfterMove(board, move))

  def legalMovesFrom(board: Board, from: Square): List[Move] =
    legalMoves(board).filter(_.from == from)

  def isInCheck(board: Board, color: Color): Boolean =
    findKing(board, color).exists(sq => isAttackedBy(board, sq, color.opposite)) // [MONAD]

  def gameStatus(board: Board): GameStatus =
    val moves     = legalMoves(board)
    val inCheck   = isInCheck(board, board.currentPlayer)
    (moves.isEmpty, inCheck, board.halfMoveClock >= 100) match
      case (_, _, true)        => GameStatus.Draw
      case (true, true, _)     => GameStatus.Checkmate
      case (true, false, _)    => GameStatus.Stalemate
      case (false, true, _)    => GameStatus.Check
      case _                   => GameStatus.InProgress

  // ---- private helpers ----

  private def isInCheckAfterMove(board: Board, move: Move): Boolean =
    isInCheck(executeMove(board, move), board.currentPlayer)

  private def findKing(board: Board, color: Color): Option[Square] = // [MONAD]
    board.pieces.find { case (_, p) => p.role == Role.King && p.color == color }.map(_._1)

  private def isAttackedBy(board: Board, square: Square, attackerColor: Color): Boolean =
    board.pieces.exists { case (from, piece) =>
      piece.color == attackerColor && canReach(board, from, square, piece)
    }

  private def canReach(board: Board, from: Square, to: Square, piece: Piece): Boolean =
    piece.role match
      case Role.Pawn   => pawnAttacks(from, piece.color).contains(to)
      case Role.Knight => knightTargets(from).contains(to)
      case Role.Bishop => slidingTargets(board, from, piece.color, diagonals).exists(_.to == to)
      case Role.Rook   => slidingTargets(board, from, piece.color, straights).exists(_.to == to)
      case Role.Queen  => slidingTargets(board, from, piece.color, allDirections).exists(_.to == to)
      case Role.King   => adjacentSquares(from).contains(to)

  private def pseudoLegalMoves(board: Board): List[Move] =
    board.pieces.collect {
      case (sq, piece) if piece.color == board.currentPlayer =>
        movesForPiece(board, sq, piece)
    }.flatten.toList

  private def movesForPiece(board: Board, sq: Square, piece: Piece): List[Move] =
    piece.role match
      case Role.Pawn   => pawnMoves(board, sq, piece.color)
      case Role.Knight => knightTargets(sq).filterNot(board.isOccupiedBy(_, piece.color)).map(Move(sq, _))
      case Role.Bishop => slidingTargets(board, sq, piece.color, diagonals)
      case Role.Rook   => slidingTargets(board, sq, piece.color, straights)
      case Role.Queen  => slidingTargets(board, sq, piece.color, allDirections)
      case Role.King   => kingMoves(board, sq, piece.color)

  // ---- direction constants ----
  private val diagonals    = List((-1,-1), (-1,1), (1,-1), (1,1))
  private val straights    = List((-1,0),  (1,0),  (0,-1), (0,1))
  private val allDirections = diagonals ++ straights

  // ---- pawn logic ----
  private def pawnMoves(board: Board, sq: Square, color: Color): List[Move] =
    val dir       = if color == Color.White then 1 else -1
    val startRank = if color == Color.White then 1 else 6
    val promRank  = if color == Color.White then 7 else 0

    val oneStep = Square.fromIndices(sq.fileIdx, sq.rankIdx + dir).filter(!board.isOccupied(_)) // [MONAD]
    val twoStep = if sq.rankIdx == startRank then
      oneStep.flatMap(_ => Square.fromIndices(sq.fileIdx, sq.rankIdx + 2 * dir)).filter(!board.isOccupied(_)) // [MONAD]
    else None

    val captures   = pawnAttacks(sq, color).filter(board.isEnemy(_, color))
    val enPassant  = board.enPassantTarget.toList.filter(pawnAttacks(sq, color).contains) // [MONAD]

    val rawMoves = (oneStep.toList ++ twoStep.toList ++ captures ++ enPassant).map(Move(sq, _))

    // Expand promotions
    rawMoves.flatMap { m =>
      if m.to.rankIdx == promRank then
        List(Role.Queen, Role.Rook, Role.Bishop, Role.Knight).map(r => m.copy(promotion = Some(r)))
      else List(m)
    }

  private def pawnAttacks(sq: Square, color: Color): List[Square] =
    val dir = if color == Color.White then 1 else -1
    List(
      Square.fromIndices(sq.fileIdx - 1, sq.rankIdx + dir),
      Square.fromIndices(sq.fileIdx + 1, sq.rankIdx + dir)
    ).flatten // [MONAD] - flatten removes None values

  // ---- knight ----
  private def knightTargets(sq: Square): List[Square] =
    List((-2,-1),(-2,1),(-1,-2),(-1,2),(1,-2),(1,2),(2,-1),(2,1))
      .flatMap { (df, dr) => Square.fromIndices(sq.fileIdx + df, sq.rankIdx + dr) } // [MONAD]

  // ---- sliding pieces ----
  // [CLOSURE] - inner `ray` captures board, sq, color, df, dr from enclosing scope
  private def slidingTargets(
    board: Board, sq: Square, color: Color,
    directions: List[(Int, Int)]
  ): List[Move] =
    directions.flatMap { (df, dr) =>
      def ray(f: Int, r: Int): List[Move] = // [CLOSURE]
        Square.fromIndices(f, r) match
          case None         => Nil
          case Some(target) =>
            if board.isOccupiedBy(target, color) then Nil
            else if board.isEnemy(target, color)  then List(Move(sq, target))
            else Move(sq, target) :: ray(f + df, r + dr)
      ray(sq.fileIdx + df, sq.rankIdx + dr)
    }

  // ---- king ----
  private def adjacentSquares(sq: Square): List[Square] =
    List((-1,-1),(-1,0),(-1,1),(0,-1),(0,1),(1,-1),(1,0),(1,1))
      .flatMap { (df, dr) => Square.fromIndices(sq.fileIdx + df, sq.rankIdx + dr) } // [MONAD]

  private def kingMoves(board: Board, sq: Square, color: Color): List[Move] =
    val normal = adjacentSquares(sq)
      .filterNot(board.isOccupiedBy(_, color))
      .map(Move(sq, _))
    normal ++ castlingMoves(board, sq, color)

  private def castlingMoves(board: Board, sq: Square, color: Color): List[Move] =
    val rank = if color == Color.White then Rank.R1 else Rank.R8
    if sq != Square(File.E, rank) || isInCheck(board, color) then Nil
    else
      // [CLOSURE] - castleSide captures board, color, rank from outer scope
      def castleSide(rookFile: File, passThroughFiles: List[File], emptyFiles: List[File], destFile: File): Option[Move] = // [CLOSURE]
        val rookSq  = Square(rookFile, rank)
        val hasRook = board.pieceAt(rookSq).exists(p => p.role == Role.Rook && p.color == color) // [MONAD]
        val emptyOk = emptyFiles.forall(f => !board.isOccupied(Square(f, rank)))
        val safeOk  = passThroughFiles.forall(f => !isAttackedBy(board, Square(f, rank), color.opposite))
        Option.when(hasRook && emptyOk && safeOk)(Move(sq, Square(destFile, rank))) // [MONAD]

      val kingside  = Option.when(board.castlingRights.kingside(color))(
        castleSide(File.H, List(File.F, File.G), List(File.F, File.G), File.G)
      ).flatten // [MONAD]
      val queenside = Option.when(board.castlingRights.queenside(color))(
        castleSide(File.A, List(File.D, File.C), List(File.B, File.C, File.D), File.C)
      ).flatten // [MONAD]
      List(kingside, queenside).flatten

  // ---- execute move ----
  private def executeMove(board: Board, move: Move): Board =
    val movingPiece = board.pieces(move.from) // safe: move was validated
    val isPawnMove  = movingPiece.role == Role.Pawn
    val isCapture   = board.isOccupied(move.to)

    // En passant: which pawn gets captured? // [MONAD]
    val epCaptureSquare: Option[Square] =
      board.enPassantTarget
        .filter(_ == move.to)
        .filter(_ => isPawnMove)
        .flatMap { epSq =>
          val dir = if movingPiece.color == Color.White then -1 else 1
          Square.fromIndices(epSq.fileIdx, epSq.rankIdx + dir)
        }

    // New en passant target for next move // [MONAD]
    val newEpTarget: Option[Square] =
      Option.when(isPawnMove && math.abs(move.to.rankIdx - move.from.rankIdx) == 2)(
        Square.fromIndices(move.from.fileIdx, (move.from.rankIdx + move.to.rankIdx) / 2)
      ).flatten

    val movedPiece = move.promotion.fold(movingPiece)(r => Piece(r, movingPiece.color)) // [MONAD]

    // Apply normal move
    val p1 = board.pieces - move.from + (move.to -> movedPiece)

    // Remove en-passant captured pawn // [MONAD]
    val p2 = epCaptureSquare.fold(p1)(p1 - _)

    // Move rook for castling
    val p3 = if movingPiece.role == Role.King then
      val castleRank = if movingPiece.color == Color.White then Rank.R1 else Rank.R8
      val fileDiff = move.to.fileIdx - move.from.fileIdx
      if fileDiff == 2 then       // kingside
        val rFrom = Square(File.H, castleRank)
        val rTo   = Square(File.F, castleRank)
        p2 - rFrom + (rTo -> Piece(Role.Rook, movingPiece.color))
      else if fileDiff == -2 then // queenside
        val rFrom = Square(File.A, castleRank)
        val rTo   = Square(File.D, castleRank)
        p2 - rFrom + (rTo -> Piece(Role.Rook, movingPiece.color))
      else p2
    else p2

    val newCastling   = updateCastlingRights(board.castlingRights, move, movingPiece, board.pieces.get(move.to))
    val newHalfClock  = if isPawnMove || isCapture || epCaptureSquare.isDefined then 0 else board.halfMoveClock + 1
    val newFullMove   = if movingPiece.color == Color.Black then board.fullMoveNumber + 1 else board.fullMoveNumber

    Board(
      pieces          = p3,
      currentPlayer   = board.currentPlayer.opposite,
      enPassantTarget = newEpTarget,
      castlingRights  = newCastling,
      halfMoveClock   = newHalfClock,
      fullMoveNumber  = newFullMove
    )

  private def updateCastlingRights(
    rights: CastlingRights,
    move: Move,
    movingPiece: Piece,
    capturedPiece: Option[Piece]
  ): CastlingRights =
    val afterMover = movingPiece.role match
      case Role.King => rights.disableAll(movingPiece.color)
      case Role.Rook =>
        val c    = movingPiece.color
        val rank = if c == Color.White then Rank.R1 else Rank.R8
        if move.from == Square(File.H, rank) then rights.disableKingside(c)
        else if move.from == Square(File.A, rank) then rights.disableQueenside(c)
        else rights
      case _ => rights

    // Also disable if opponent's rook is captured // [MONAD]
    capturedPiece.filter(_.role == Role.Rook).fold(afterMover) { rook =>
      val rank = if rook.color == Color.White then Rank.R1 else Rank.R8
      if move.to == Square(File.H, rank) then afterMover.disableKingside(rook.color)
      else if move.to == Square(File.A, rank) then afterMover.disableQueenside(rook.color)
      else afterMover
    }
