package chess.model

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

class MoveValidatorExtendedSpec extends AnyWordSpec with Matchers:

  // Minimal board helper — only King + Rook(s), no other pieces
  private def minimalBoard(
    pieces:        Map[Square, Piece],
    currentPlayer: Color              = Color.White,
    castling:      CastlingRights     = CastlingRights(false, false, false, false),
    ep:            Option[Square]     = None,
    halfClock:     Int                = 0
  ): Board =
    Board(pieces, currentPlayer, ep, castling, halfClock, fullMoveNumber = 1)

  // ── En Passant ───────────────────────────────────────────────────────────

  "MoveValidator en passant" should {

    "allow white pawn to capture en passant" in {
      // White pawn e5, black pawn just moved from d7→d5 (ep target = d6)
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R5) -> Piece(Role.Pawn,  Color.White),
          Square(File.D, Rank.R5) -> Piece(Role.Pawn,  Color.Black),
          Square(File.E, Rank.R1) -> Piece(Role.King,  Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King,  Color.Black),
        ),
        ep = Some(Square(File.D, Rank.R6))
      )
      val move   = Move(Square(File.E, Rank.R5), Square(File.D, Rank.R6))
      val result = MoveValidator.applyMove(board, move)
      result.isSuccess shouldBe true
    }

    "remove the captured pawn after en passant" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R5) -> Piece(Role.Pawn, Color.White),
          Square(File.D, Rank.R5) -> Piece(Role.Pawn, Color.Black),
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
        ),
        ep = Some(Square(File.D, Rank.R6))
      )
      val move  = Move(Square(File.E, Rank.R5), Square(File.D, Rank.R6))
      val board2 = MoveValidator.applyMove(board, move).toOption.get
      board2.pieceAt(Square(File.D, Rank.R5)) shouldBe None   // captured pawn gone
      board2.pieceAt(Square(File.D, Rank.R6)) shouldBe Some(Piece(Role.Pawn, Color.White))
    }

    "allow black pawn to capture en passant" in {
      // Black pawn d4, white pawn just moved from e2→e4 (ep target = e3)
      val board = minimalBoard(
        pieces = Map(
          Square(File.D, Rank.R4) -> Piece(Role.Pawn, Color.Black),
          Square(File.E, Rank.R4) -> Piece(Role.Pawn, Color.White),
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
        ),
        currentPlayer = Color.Black,
        ep = Some(Square(File.E, Rank.R3))
      )
      val move   = Move(Square(File.D, Rank.R4), Square(File.E, Rank.R3))
      val result = MoveValidator.applyMove(board, move)
      result.isSuccess shouldBe true
    }

    "set enPassantTarget after a pawn double-step" in {
      val result = MoveValidator.applyMove(Board.initial, Move(Square(File.E, Rank.R2), Square(File.E, Rank.R4)))
      result.toOption.map(_.enPassantTarget) shouldBe Some(Some(Square(File.E, Rank.R3)))
    }

    "clear enPassantTarget after a non-pawn move" in {
      val result = for
        b1 <- MoveValidator.applyMove(Board.initial, Move(Square(File.E, Rank.R2), Square(File.E, Rank.R4)))
        b2 <- MoveValidator.applyMove(b1, Move(Square(File.E, Rank.R7), Square(File.E, Rank.R5)))
        b3 <- MoveValidator.applyMove(b2, Move(Square(File.G, Rank.R1), Square(File.F, Rank.R3)))
      yield b3
      result.toOption.map(_.enPassantTarget) shouldBe Some(None)
    }
  }

  // ── Castling ─────────────────────────────────────────────────────────────

  "MoveValidator castling" should {

    "allow white kingside castling" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.H, Rank.R1) -> Piece(Role.Rook, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
        ),
        castling = CastlingRights(whiteKingside = true, whiteQueenside = false,
                                  blackKingside = false, blackQueenside = false)
      )
      val move   = Move(Square(File.E, Rank.R1), Square(File.G, Rank.R1))
      val result = MoveValidator.applyMove(board, move)
      result.isSuccess shouldBe true
      result.toOption.flatMap(_.pieceAt(Square(File.G, Rank.R1))) shouldBe Some(Piece(Role.King, Color.White))
      result.toOption.flatMap(_.pieceAt(Square(File.F, Rank.R1))) shouldBe Some(Piece(Role.Rook, Color.White))
    }

    "allow white queenside castling" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.A, Rank.R1) -> Piece(Role.Rook, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
        ),
        castling = CastlingRights(whiteKingside = false, whiteQueenside = true,
                                  blackKingside = false, blackQueenside = false)
      )
      val move   = Move(Square(File.E, Rank.R1), Square(File.C, Rank.R1))
      val result = MoveValidator.applyMove(board, move)
      result.isSuccess shouldBe true
      result.toOption.flatMap(_.pieceAt(Square(File.C, Rank.R1))) shouldBe Some(Piece(Role.King, Color.White))
      result.toOption.flatMap(_.pieceAt(Square(File.D, Rank.R1))) shouldBe Some(Piece(Role.Rook, Color.White))
    }

    "allow black kingside castling" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
          Square(File.H, Rank.R8) -> Piece(Role.Rook, Color.Black),
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
        ),
        currentPlayer = Color.Black,
        castling = CastlingRights(whiteKingside = false, whiteQueenside = false,
                                  blackKingside = true,  blackQueenside = false)
      )
      val move   = Move(Square(File.E, Rank.R8), Square(File.G, Rank.R8))
      val result = MoveValidator.applyMove(board, move)
      result.isSuccess shouldBe true
      result.toOption.flatMap(_.pieceAt(Square(File.G, Rank.R8))) shouldBe Some(Piece(Role.King, Color.Black))
      result.toOption.flatMap(_.pieceAt(Square(File.F, Rank.R8))) shouldBe Some(Piece(Role.Rook, Color.Black))
    }

    "allow black queenside castling" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
          Square(File.A, Rank.R8) -> Piece(Role.Rook, Color.Black),
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
        ),
        currentPlayer = Color.Black,
        castling = CastlingRights(whiteKingside = false, whiteQueenside = false,
                                  blackKingside = false, blackQueenside = true)
      )
      val move   = Move(Square(File.E, Rank.R8), Square(File.C, Rank.R8))
      val result = MoveValidator.applyMove(board, move)
      result.isSuccess shouldBe true
      result.toOption.flatMap(_.pieceAt(Square(File.C, Rank.R8))) shouldBe Some(Piece(Role.King, Color.Black))
      result.toOption.flatMap(_.pieceAt(Square(File.D, Rank.R8))) shouldBe Some(Piece(Role.Rook, Color.Black))
    }

    "forbid castling when king is in check" in {
      // White king on e1 attacked by black rook on e8
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.H, Rank.R1) -> Piece(Role.Rook, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.Rook, Color.Black),
          Square(File.A, Rank.R8) -> Piece(Role.King, Color.Black),
        ),
        castling = CastlingRights(whiteKingside = true, whiteQueenside = false,
                                  blackKingside = false, blackQueenside = false)
      )
      val move = Move(Square(File.E, Rank.R1), Square(File.G, Rank.R1))
      MoveValidator.applyMove(board, move).isFailure shouldBe true
    }

    "disable castling rights after king moves" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.H, Rank.R1) -> Piece(Role.Rook, Color.White),
          Square(File.A, Rank.R1) -> Piece(Role.Rook, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
        ),
        castling = CastlingRights(whiteKingside = true, whiteQueenside = true,
                                  blackKingside = false, blackQueenside = false)
      )
      val move   = Move(Square(File.E, Rank.R1), Square(File.F, Rank.R1))
      val result = MoveValidator.applyMove(board, move).toOption.get
      result.castlingRights.whiteKingside  shouldBe false
      result.castlingRights.whiteQueenside shouldBe false
    }

    "disable kingside castling right when kingside rook moves" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.H, Rank.R1) -> Piece(Role.Rook, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
        ),
        castling = CastlingRights(whiteKingside = true, whiteQueenside = false,
                                  blackKingside = false, blackQueenside = false)
      )
      val move   = Move(Square(File.H, Rank.R1), Square(File.G, Rank.R1))
      val result = MoveValidator.applyMove(board, move).toOption.get
      result.castlingRights.whiteKingside shouldBe false
    }

    "disable queenside castling right when queenside rook moves" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.A, Rank.R1) -> Piece(Role.Rook, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
        ),
        castling = CastlingRights(whiteKingside = false, whiteQueenside = true,
                                  blackKingside = false, blackQueenside = false)
      )
      val move   = Move(Square(File.A, Rank.R1), Square(File.B, Rank.R1))
      val result = MoveValidator.applyMove(board, move).toOption.get
      result.castlingRights.whiteQueenside shouldBe false
    }

    "disable opponent queenside castling right when capturing opponent's a-rook" in {
      // White rook captures black a8 rook
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King,  Color.White),
          Square(File.A, Rank.R7) -> Piece(Role.Rook,  Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King,  Color.Black),
          Square(File.A, Rank.R8) -> Piece(Role.Rook,  Color.Black),
        ),
        castling = CastlingRights(whiteKingside = false, whiteQueenside = false,
                                  blackKingside = false, blackQueenside = true)
      )
      val move   = Move(Square(File.A, Rank.R7), Square(File.A, Rank.R8))
      val result = MoveValidator.applyMove(board, move).toOption.get
      result.castlingRights.blackQueenside shouldBe false
    }

    "disable opponent kingside castling right when capturing opponent's h-rook" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King,  Color.White),
          Square(File.H, Rank.R7) -> Piece(Role.Rook,  Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King,  Color.Black),
          Square(File.H, Rank.R8) -> Piece(Role.Rook,  Color.Black),
        ),
        castling = CastlingRights(whiteKingside = false, whiteQueenside = false,
                                  blackKingside = true, blackQueenside = false)
      )
      val move   = Move(Square(File.H, Rank.R7), Square(File.H, Rank.R8))
      val result = MoveValidator.applyMove(board, move).toOption.get
      result.castlingRights.blackKingside shouldBe false
    }

    "disable white kingside castling right when black captures white h1-rook" in {
      // Black rook captures white h1 rook → white kingside right disabled
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.H, Rank.R1) -> Piece(Role.Rook, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
          Square(File.H, Rank.R3) -> Piece(Role.Rook, Color.Black),
        ),
        currentPlayer = Color.Black,
        castling = CastlingRights(whiteKingside = true, whiteQueenside = false,
                                  blackKingside = false, blackQueenside = false)
      )
      val move   = Move(Square(File.H, Rank.R3), Square(File.H, Rank.R1))
      val result = MoveValidator.applyMove(board, move).toOption.get
      result.castlingRights.whiteKingside shouldBe false
    }

    "disable white queenside castling right when black captures white a1-rook" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.A, Rank.R1) -> Piece(Role.Rook, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
          Square(File.A, Rank.R3) -> Piece(Role.Rook, Color.Black),
        ),
        currentPlayer = Color.Black,
        castling = CastlingRights(whiteKingside = false, whiteQueenside = true,
                                  blackKingside = false, blackQueenside = false)
      )
      val move   = Move(Square(File.A, Rank.R3), Square(File.A, Rank.R1))
      val result = MoveValidator.applyMove(board, move).toOption.get
      result.castlingRights.whiteQueenside shouldBe false
    }
  }

  // ── Promotion to non-Queen pieces ─────────────────────────────────────────

  "MoveValidator pawn promotion" should {

    def promoBoard: Board =
      minimalBoard(
        pieces = Map(
          Square(File.A, Rank.R7) -> Piece(Role.Pawn, Color.White),
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
        )
      )

    "promote to Rook" in {
      val result = MoveValidator.applyMove(promoBoard, Move(Square(File.A, Rank.R7), Square(File.A, Rank.R8), Some(Role.Rook)))
      result.isSuccess shouldBe true
      result.toOption.flatMap(_.pieceAt(Square(File.A, Rank.R8))) shouldBe Some(Piece(Role.Rook, Color.White))
    }

    "promote to Bishop" in {
      val result = MoveValidator.applyMove(promoBoard, Move(Square(File.A, Rank.R7), Square(File.A, Rank.R8), Some(Role.Bishop)))
      result.isSuccess shouldBe true
      result.toOption.flatMap(_.pieceAt(Square(File.A, Rank.R8))) shouldBe Some(Piece(Role.Bishop, Color.White))
    }

    "promote to Knight" in {
      val result = MoveValidator.applyMove(promoBoard, Move(Square(File.A, Rank.R7), Square(File.A, Rank.R8), Some(Role.Knight)))
      result.isSuccess shouldBe true
      result.toOption.flatMap(_.pieceAt(Square(File.A, Rank.R8))) shouldBe Some(Piece(Role.Knight, Color.White))
    }

    "promote black pawn to Queen on rank 1" in {
      val blackPromoBoard = minimalBoard(
        pieces = Map(
          Square(File.A, Rank.R2) -> Piece(Role.Pawn, Color.Black),
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
        ),
        currentPlayer = Color.Black
      )
      val result = MoveValidator.applyMove(blackPromoBoard,
        Move(Square(File.A, Rank.R2), Square(File.A, Rank.R1), Some(Role.Queen)))
      result.isSuccess shouldBe true
      result.toOption.flatMap(_.pieceAt(Square(File.A, Rank.R1))) shouldBe Some(Piece(Role.Queen, Color.Black))
    }
  }

  // ── Half-move clock ───────────────────────────────────────────────────────

  "MoveValidator half-move clock" should {

    "increment on quiet knight move (non-pawn, non-capture)" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.G, Rank.R1) -> Piece(Role.Knight, Color.White),
          Square(File.E, Rank.R1) -> Piece(Role.King,   Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King,   Color.Black),
        ),
        halfClock = 5
      )
      val result = MoveValidator.applyMove(board, Move(Square(File.G, Rank.R1), Square(File.F, Rank.R3)))
      result.toOption.map(_.halfMoveClock) shouldBe Some(6)
    }

    "reset to 0 on pawn move" in {
      val result = MoveValidator.applyMove(Board.initial, Move(Square(File.E, Rank.R2), Square(File.E, Rank.R4)))
      result.toOption.map(_.halfMoveClock) shouldBe Some(0)
    }

    "reset to 0 on capture" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King,  Color.White),
          Square(File.A, Rank.R1) -> Piece(Role.Rook,  Color.White),
          Square(File.A, Rank.R8) -> Piece(Role.Rook,  Color.Black),
          Square(File.E, Rank.R8) -> Piece(Role.King,  Color.Black),
        ),
        halfClock = 40
      )
      val result = MoveValidator.applyMove(board, Move(Square(File.A, Rank.R1), Square(File.A, Rank.R8)))
      result.toOption.map(_.halfMoveClock) shouldBe Some(0)
    }
  }

  // ── Full-move number ──────────────────────────────────────────────────────

  "MoveValidator full-move number" should {

    "increment after Black's move" in {
      val result = for
        b1 <- MoveValidator.applyMove(Board.initial, Move(Square(File.E, Rank.R2), Square(File.E, Rank.R4)))
        b2 <- MoveValidator.applyMove(b1, Move(Square(File.E, Rank.R7), Square(File.E, Rank.R5)))
      yield b2
      result.toOption.map(_.fullMoveNumber) shouldBe Some(2)
    }

    "not increment after White's move" in {
      val result = MoveValidator.applyMove(Board.initial, Move(Square(File.E, Rank.R2), Square(File.E, Rank.R4)))
      result.toOption.map(_.fullMoveNumber) shouldBe Some(1)
    }
  }

  // ── Game status ───────────────────────────────────────────────────────────

  "MoveValidator.gameStatus" should {

    "return InProgress for initial board" in {
      MoveValidator.gameStatus(Board.initial) shouldBe GameStatus.InProgress
    }

    "return Check when current player's king is under attack" in {
      // White king on e1, black rook on e8 gives check (clear file)
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.Rook, Color.Black),
          Square(File.A, Rank.R8) -> Piece(Role.King, Color.Black),
        )
      )
      MoveValidator.gameStatus(board) shouldBe GameStatus.Check
    }

    "return Stalemate when player has no legal moves and is not in check" in {
      // Classic stalemate: white king on a8, black queen on b6, black king on c8
      // White to move — king on a8 is trapped but not in check
      val board = minimalBoard(
        pieces = Map(
          Square(File.A, Rank.R8) -> Piece(Role.King,  Color.White),
          Square(File.B, Rank.R6) -> Piece(Role.Queen, Color.Black),
          Square(File.C, Rank.R8) -> Piece(Role.King,  Color.Black),
        )
      )
      MoveValidator.gameStatus(board) shouldBe GameStatus.Stalemate
    }

    "return Checkmate when player has no legal moves and is in check" in {
      // White king a1, black rook a8 (check on file a), black rook b3 (covers b1+b2)
      // King has no escape: a2 (file a), b1 (file b), b2 (file b) all covered
      val board = minimalBoard(
        pieces = Map(
          Square(File.A, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.A, Rank.R8) -> Piece(Role.Rook, Color.Black),
          Square(File.B, Rank.R3) -> Piece(Role.Rook, Color.Black),
          Square(File.H, Rank.R8) -> Piece(Role.King, Color.Black),
        )
      )
      MoveValidator.gameStatus(board) shouldBe GameStatus.Checkmate
    }

    "return Draw when halfMoveClock reaches 100" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
        ),
        halfClock = 100
      )
      MoveValidator.gameStatus(board) shouldBe GameStatus.Draw
    }
  }

  // ── legalMovesFrom ────────────────────────────────────────────────────────

  "MoveValidator.legalMovesFrom" should {

    "return legal moves for a pawn at e2" in {
      val moves = MoveValidator.legalMovesFrom(Board.initial, Square(File.E, Rank.R2))
      moves.map(_.to) should contain(Square(File.E, Rank.R4))
      moves.map(_.to) should contain(Square(File.E, Rank.R3))
    }

    "return empty list for an empty square" in {
      val moves = MoveValidator.legalMovesFrom(Board.initial, Square(File.E, Rank.R5))
      moves shouldBe empty
    }

    "return empty list for opponent's piece square" in {
      // Black pawn on e7, but it's white's turn
      val moves = MoveValidator.legalMovesFrom(Board.initial, Square(File.E, Rank.R7))
      moves shouldBe empty
    }
  }

  // ── isInCheck ─────────────────────────────────────────────────────────────

  "MoveValidator.isInCheck" should {

    "return false for initial board (White)" in {
      MoveValidator.isInCheck(Board.initial, Color.White) shouldBe false
    }

    "return true when king is attacked by rook" in {
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
          Square(File.E, Rank.R8) -> Piece(Role.Rook, Color.Black),
          Square(File.A, Rank.R8) -> Piece(Role.King, Color.Black),
        )
      )
      MoveValidator.isInCheck(board, Color.White) shouldBe true
    }

    "return false when king cannot be found (no king on board)" in {
      // Edge case: board without a king — isInCheck uses Option.exists → returns false
      val board = minimalBoard(
        pieces = Map(
          Square(File.E, Rank.R4) -> Piece(Role.Pawn, Color.White),
        )
      )
      MoveValidator.isInCheck(board, Color.White) shouldBe false
    }
  }
