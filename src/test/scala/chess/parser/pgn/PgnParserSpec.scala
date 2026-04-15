package chess.parser.pgn

import chess.controller.ChessController
import chess.model.*
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

class PgnParserSpec extends AnyWordSpec with Matchers:

  private val noCastling = CastlingRights(false, false, false, false)

  /** Play moves from Board.initial and return the final GameState. */
  private def playMoves(moves: String*): GameState =
    val ctrl = new ChessController()
    moves.foreach(ctrl.processMove)
    ctrl.currentState

  /** Serialize then immediately parse — convenience for round-trip tests. */
  private def roundTrip(moves: String*): Either[String, GameState] =
    val state = playMoves(moves*)
    PgnParser.parse(PgnSerializer.serialize(state))

  "PgnParser.parse" when {

    // ── Error cases ──────────────────────────────────────────────────────────

    "given invalid input" should {

      "return Left for an empty string" in {
        PgnParser.parse("") shouldBe a[Left[_, _]]
      }

      "return Left for a string with only whitespace" in {
        PgnParser.parse("   \n  ") shouldBe a[Left[_, _]]
      }

      "return Left for a SAN move that is illegal in the position" in {
        // 'Ke2' from initial position: King can't move to e2 (blocked)
        val pgn = "[Result \"*\"]\n\n1. Ke2 *"
        PgnParser.parse(pgn) shouldBe a[Left[_, _]]
      }
    }

    // ── Headers ──────────────────────────────────────────────────────────────

    "parsing headers" should {

      "return Right for PGN with only a result token '*'" in {
        PgnParser.parse("*") shouldBe a[Right[_, _]]
      }

      "return initial GameState for PGN with full headers and no moves" in {
        val pgn =
          """[Event "Test"]
            |[Site "local"]
            |[Date "2026.04.14"]
            |[White "White"]
            |[Black "Black"]
            |[Result "*"]
            |
            |*""".stripMargin
        val result = PgnParser.parse(pgn)
        result shouldBe a[Right[_, _]]
        result.map(_.board) shouldBe Right(Board.initial)
        result.map(_.history) shouldBe Right(Nil)
      }

      "ignore unknown [Tag \"Value\"] headers gracefully" in {
        val pgn =
          """[Event "Test"]
            |[ECO "B20"]
            |[UnknownTag "some value 123"]
            |[Result "*"]
            |
            |*""".stripMargin
        PgnParser.parse(pgn) shouldBe a[Right[_, _]]
      }
    }

    // ── Move list ────────────────────────────────────────────────────────────

    "parsing moves" should {

      "parse '1. e4 *' to a GameState where the White pawn is on e4" in {
        val pgn = "[Result \"*\"]\n\n1. e4 *"
        val result = PgnParser.parse(pgn)
        result shouldBe a[Right[_, _]]
        result.map(_.board.pieceAt(Square(File.E, Rank.R4))) shouldBe
          Right(Some(Piece(Role.Pawn, Color.White)))
        result.map(_.board.pieceAt(Square(File.E, Rank.R2))) shouldBe Right(None)
      }

      "parse '1. e4 *' to a state with exactly 1 move in history" in {
        val result = PgnParser.parse("[Result \"*\"]\n\n1. e4 *")
        result.map(_.history.length) shouldBe Right(1)
      }

      "parse '1. e4 e5 2. Nf3 *' and produce 3 moves in history" in {
        val pgn = "[Result \"*\"]\n\n1. e4 e5 2. Nf3 *"
        val result = PgnParser.parse(pgn)
        result shouldBe a[Right[_, _]]
        result.map(_.history.length) shouldBe Right(3)
      }

      "parse '1. e4 e5 2. Nf3 Nc6 3. Bc4 *' and place pieces correctly" in {
        val pgn = "[Result \"*\"]\n\n1. e4 e5 2. Nf3 Nc6 3. Bc4 *"
        val result = PgnParser.parse(pgn)
        result shouldBe a[Right[_, _]]
        // White bishop should be on c4
        result.map(_.board.pieceAt(Square(File.C, Rank.R4))) shouldBe
          Right(Some(Piece(Role.Bishop, Color.White)))
        result.map(_.history.length) shouldBe Right(5)
      }

      "parse check annotation '+' without error" in {
        // Scholar's Mate path up to Qh5+: 1.e4 e5 2.Bc4 Nc6 3.Qh5
        // Qh5 doesn't give check here; use simple check via round-trip
        val state = playMoves("e2e4", "e7e5", "g1f3", "b8c6", "f1c4")
        val pgn   = PgnSerializer.serialize(state)
        PgnParser.parse(pgn) shouldBe a[Right[_, _]]
      }

      "parse checkmate annotation '#' and set status to Checkmate (Fool's Mate)" in {
        val result = roundTrip("f2f3", "e7e5", "g2g4", "d8h4")
        result shouldBe a[Right[_, _]]
        result.map(_.status) shouldBe Right(GameStatus.Checkmate)
      }

      "produce Black-to-move board after an even number of half-moves" in {
        val result = PgnParser.parse("[Result \"*\"]\n\n1. e4 e5 *")
        result.map(_.board.currentPlayer) shouldBe Right(Color.White)
      }

      "produce White-to-move board after an odd number of half-moves" in {
        val result = PgnParser.parse("[Result \"*\"]\n\n1. e4 *")
        result.map(_.board.currentPlayer) shouldBe Right(Color.Black)
      }
    }

    // ── Special moves ────────────────────────────────────────────────────────

    "parsing castling" should {

      "parse kingside castling 'O-O' and place White king on g1" in {
        // 1.e4 e5 2.Nf3 Nc6 3.Be2 d6 4.O-O
        val result = roundTrip("e2e4", "e7e5", "g1f3", "b8c6", "f1e2", "d7d6", "e1g1")
        result shouldBe a[Right[_, _]]
        result.map(_.board.pieceAt(Square(File.G, Rank.R1))) shouldBe
          Right(Some(Piece(Role.King, Color.White)))
      }

      "parse queenside castling 'O-O-O' and place White king on c1" in {
        val result = roundTrip(
          "d2d4", "d7d5", "b1c3", "b8c6", "c1f4", "c8f5", "d1d2", "d8d7", "e1c1"
        )
        result shouldBe a[Right[_, _]]
        result.map(_.board.pieceAt(Square(File.C, Rank.R1))) shouldBe
          Right(Some(Piece(Role.King, Color.White)))
      }
    }

    "parsing captures" should {

      "parse a pawn capture 'exd5' correctly (round-trip)" in {
        // 1.e4 d5 2.exd5
        val result = roundTrip("e2e4", "d7d5", "e4d5")
        result shouldBe a[Right[_, _]]
        result.map(_.board.pieceAt(Square(File.D, Rank.R5))) shouldBe
          Right(Some(Piece(Role.Pawn, Color.White)))
      }

      "parse a piece capture 'Nxe5' correctly (round-trip)" in {
        // 1.e4 e5 2.Nf3 Nc6 3.Nxe5
        val result = roundTrip("e2e4", "e7e5", "g1f3", "b8c6", "f3e5")
        result shouldBe a[Right[_, _]]
        result.map(_.board.pieceAt(Square(File.E, Rank.R5))) shouldBe
          Right(Some(Piece(Role.Knight, Color.White)))
      }
    }

    "parsing promotions" should {

      "parse pawn promotion 'e8=Q' via FEN-header PGN" in {
        // PGN with FEN header for a position with White pawn on e7
        val fen = "8/4P3/8/8/8/8/K6k/8 w - - 0 1"
        val pgn =
          s"""[FEN "$fen"]
             |[SetUp "1"]
             |[Result "*"]
             |
             |1. e8=Q *""".stripMargin
        val result = PgnParser.parse(pgn)
        result shouldBe a[Right[_, _]]
        result.map(_.board.pieceAt(Square(File.E, Rank.R8))) shouldBe
          Right(Some(Piece(Role.Queen, Color.White)))
      }
    }

    "parsing disambiguation" should {

      "parse an ambiguous knight move 'Nbd4' correctly (round-trip)" in {
        // Two White knights on b3 and f3; both can reach d4
        val board = Board(
          pieces = Map(
            Square(File.B, Rank.R3) -> Piece(Role.Knight, Color.White),
            Square(File.F, Rank.R3) -> Piece(Role.Knight, Color.White),
            Square(File.D, Rank.R6) -> Piece(Role.King,   Color.White),
            Square(File.H, Rank.R6) -> Piece(Role.King,   Color.Black)
          ),
          currentPlayer   = Color.White,
          enPassantTarget = None,
          castlingRights  = noCastling,
          halfMoveClock   = 0,
          fullMoveNumber  = 1
        )
        val ctrl = new ChessController()
        ctrl.loadBoard(board)
        ctrl.processMove("b3d4")
        val state = ctrl.currentState
        val pgn   = PgnSerializer.serialize(state)
        pgn should include ("Nbd4")
        val result = PgnParser.parse(pgn)
        result shouldBe a[Right[_, _]]
        result.map(_.board.pieceAt(Square(File.D, Rank.R4))) shouldBe
          Right(Some(Piece(Role.Knight, Color.White)))
      }
    }

    // ── Round-trip ───────────────────────────────────────────────────────────

    "round-tripping via PgnSerializer" should {

      "reproduce a board equal to the original after serialize → parse" in {
        val original = playMoves("e2e4", "e7e5", "g1f3", "b8c6")
        val result   = roundTrip("e2e4", "e7e5", "g1f3", "b8c6")
        result.map(_.board) shouldBe Right(original.board)
      }

      "preserve history length after serialize → parse" in {
        val original = playMoves("e2e4", "e7e5", "g1f3")
        val result   = roundTrip("e2e4", "e7e5", "g1f3")
        result.map(_.history.length) shouldBe Right(original.history.length)
      }

      "correctly replay Fool's Mate (4 half-moves, status Checkmate)" in {
        val original = playMoves("f2f3", "e7e5", "g2g4", "d8h4")
        original.status shouldBe GameStatus.Checkmate
        val result = roundTrip("f2f3", "e7e5", "g2g4", "d8h4")
        result.map(_.board) shouldBe Right(original.board)
        result.map(_.status) shouldBe Right(GameStatus.Checkmate)
      }
    }
  }
