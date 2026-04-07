package chess.parser.fen

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers
import chess.model.*
import chess.parser.BoardNotationParser

class FenParserSpec extends AnyWordSpec with Matchers:

  // Standard FEN strings
  val initialFen    = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
  val afterE4Fen    = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1"
  val noCastlingFen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w - - 0 1"
  val kingsOnlyFen  = "4k3/8/8/8/8/8/8/4K3 w - - 0 1"
  val blackTurnFen  = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR b KQkq - 0 1"

  // All 3 parser implementations under test
  val parsers: List[(String, BoardNotationParser)] = List(
    "CombinatorFenParser" -> CombinatorFenParser(),
    "FastParseFenParser"  -> FastParseFenParser(),
    "RegexFenParser"      -> RegexFenParser()
  )

  for (name, parser) <- parsers do

    s"$name" should {

      // ── Parse: initial board ─────────────────────────────────────────────

      "parse the standard initial FEN to Board.initial" in {
        parser.parse(initialFen) shouldBe Right(Board.initial)
      }

      "parse correctly — all white pawns on rank 2" in {
        val board = parser.parse(initialFen).toOption.get
        File.values.foreach { f =>
          board.pieceAt(Square(f, Rank.R2)) shouldBe Some(Piece(Role.Pawn, Color.White))
        }
      }

      "parse correctly — all black pawns on rank 7" in {
        val board = parser.parse(initialFen).toOption.get
        File.values.foreach { f =>
          board.pieceAt(Square(f, Rank.R7)) shouldBe Some(Piece(Role.Pawn, Color.Black))
        }
      }

      "parse correctly — white king on e1" in {
        val board = parser.parse(initialFen).toOption.get
        board.pieceAt(Square(File.E, Rank.R1)) shouldBe Some(Piece(Role.King, Color.White))
      }

      "parse correctly — black queen on d8" in {
        val board = parser.parse(initialFen).toOption.get
        board.pieceAt(Square(File.D, Rank.R8)) shouldBe Some(Piece(Role.Queen, Color.Black))
      }

      // ── Parse: active color ──────────────────────────────────────────────

      "parse white to move" in {
        parser.parse(initialFen).map(_.currentPlayer) shouldBe Right(Color.White)
      }

      "parse black to move" in {
        parser.parse(blackTurnFen).map(_.currentPlayer) shouldBe Right(Color.Black)
      }

      // ── Parse: castling rights ───────────────────────────────────────────

      "parse full castling rights KQkq" in {
        val rights = parser.parse(initialFen).map(_.castlingRights).toOption.get
        rights.whiteKingside  shouldBe true
        rights.whiteQueenside shouldBe true
        rights.blackKingside  shouldBe true
        rights.blackQueenside shouldBe true
      }

      "parse no castling rights '-'" in {
        val rights = parser.parse(noCastlingFen).map(_.castlingRights).toOption.get
        rights.whiteKingside  shouldBe false
        rights.whiteQueenside shouldBe false
        rights.blackKingside  shouldBe false
        rights.blackQueenside shouldBe false
      }

      "parse partial castling rights 'Kq'" in {
        val fen    = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w Kq - 0 1"
        val rights = parser.parse(fen).map(_.castlingRights).toOption.get
        rights.whiteKingside  shouldBe true
        rights.whiteQueenside shouldBe false
        rights.blackKingside  shouldBe false
        rights.blackQueenside shouldBe true
      }

      // ── Parse: en passant ────────────────────────────────────────────────

      "parse en passant target 'e3'" in {
        parser.parse(afterE4Fen).map(_.enPassantTarget) shouldBe
          Right(Some(Square(File.E, Rank.R3)))
      }

      "parse no en passant '-'" in {
        parser.parse(initialFen).map(_.enPassantTarget) shouldBe Right(None)
      }

      // ── Parse: clocks ────────────────────────────────────────────────────

      "parse halfmove clock" in {
        parser.parse(initialFen).map(_.halfMoveClock) shouldBe Right(0)
      }

      "parse fullmove number" in {
        parser.parse(initialFen).map(_.fullMoveNumber) shouldBe Right(1)
      }

      "parse non-zero clocks" in {
        val fen = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 42 7"
        val board = parser.parse(fen).toOption.get
        board.halfMoveClock  shouldBe 42
        board.fullMoveNumber shouldBe 7
      }

      // ── Parse: sparse board (only kings) ─────────────────────────────────

      "parse a board with only two kings" in {
        val board = parser.parse(kingsOnlyFen).toOption.get
        board.pieceAt(Square(File.E, Rank.R1)) shouldBe Some(Piece(Role.King, Color.White))
        board.pieceAt(Square(File.E, Rank.R8)) shouldBe Some(Piece(Role.King, Color.Black))
        board.pieces.size shouldBe 2
      }

      // ── Parse: all piece types ────────────────────────────────────────────

      "parse all 6 white piece types on rank 1 correctly" in {
        val board = parser.parse(initialFen).toOption.get
        board.pieceAt(Square(File.A, Rank.R1)) shouldBe Some(Piece(Role.Rook,   Color.White))
        board.pieceAt(Square(File.B, Rank.R1)) shouldBe Some(Piece(Role.Knight, Color.White))
        board.pieceAt(Square(File.C, Rank.R1)) shouldBe Some(Piece(Role.Bishop, Color.White))
        board.pieceAt(Square(File.D, Rank.R1)) shouldBe Some(Piece(Role.Queen,  Color.White))
        board.pieceAt(Square(File.E, Rank.R1)) shouldBe Some(Piece(Role.King,   Color.White))
        board.pieceAt(Square(File.F, Rank.R1)) shouldBe Some(Piece(Role.Bishop, Color.White))
        board.pieceAt(Square(File.G, Rank.R1)) shouldBe Some(Piece(Role.Knight, Color.White))
        board.pieceAt(Square(File.H, Rank.R1)) shouldBe Some(Piece(Role.Rook,   Color.White))
      }

      "parse all 6 black piece types on rank 8 correctly" in {
        val board = parser.parse(initialFen).toOption.get
        board.pieceAt(Square(File.A, Rank.R8)) shouldBe Some(Piece(Role.Rook,   Color.Black))
        board.pieceAt(Square(File.B, Rank.R8)) shouldBe Some(Piece(Role.Knight, Color.Black))
        board.pieceAt(Square(File.C, Rank.R8)) shouldBe Some(Piece(Role.Bishop, Color.Black))
        board.pieceAt(Square(File.D, Rank.R8)) shouldBe Some(Piece(Role.Queen,  Color.Black))
        board.pieceAt(Square(File.E, Rank.R8)) shouldBe Some(Piece(Role.King,   Color.Black))
        board.pieceAt(Square(File.F, Rank.R8)) shouldBe Some(Piece(Role.Bishop, Color.Black))
        board.pieceAt(Square(File.G, Rank.R8)) shouldBe Some(Piece(Role.Knight, Color.Black))
        board.pieceAt(Square(File.H, Rank.R8)) shouldBe Some(Piece(Role.Rook,   Color.Black))
      }

      // ── Serialize ────────────────────────────────────────────────────────

      "serialize Board.initial to standard initial FEN" in {
        parser.serialize(Board.initial) shouldBe initialFen
      }

      "serialize — active color w for White" in {
        parser.serialize(Board.initial) should include(" w ")
      }

      "serialize — active color b for Black" in {
        val blackBoard = Board.initial.copy(currentPlayer = Color.Black)
        parser.serialize(blackBoard) should include(" b ")
      }

      "serialize — castling rights KQkq" in {
        parser.serialize(Board.initial) should include("KQkq")
      }

      "serialize — no castling rights as '-'" in {
        val noCastle = Board.initial.copy(castlingRights = CastlingRights(false, false, false, false))
        parser.serialize(noCastle) should include(" - ")
      }

      "serialize — en passant target" in {
        val epBoard = Board.initial.copy(enPassantTarget = Some(Square(File.E, Rank.R3)))
        parser.serialize(epBoard) should include("e3")
      }

      "serialize — no en passant as '-'" in {
        parser.serialize(Board.initial) should include(" - ")
      }

      // ── Round-trip ───────────────────────────────────────────────────────

      "round-trip: serialize(Board.initial) → parse → Board.initial" in {
        val fen   = parser.serialize(Board.initial)
        parser.parse(fen) shouldBe Right(Board.initial)
      }

      "round-trip: parse → serialize → parse gives same board" in {
        val board1 = parser.parse(initialFen).toOption.get
        val fen    = parser.serialize(board1)
        val board2 = parser.parse(fen).toOption.get
        board2 shouldBe board1
      }

      "round-trip: sparse board (kings only)" in {
        val board = parser.parse(kingsOnlyFen).toOption.get
        val fen   = parser.serialize(board)
        parser.parse(fen) shouldBe Right(board)
      }

      // ── All parsers produce identical results ─────────────────────────────

      s"$name parse(initialFen) equals CombinatorFenParser result" in {
        val reference = CombinatorFenParser().parse(initialFen)
        parser.parse(initialFen) shouldBe reference
      }

      // ── Error handling ───────────────────────────────────────────────────

      "return Left for completely invalid input" in {
        parser.parse("not-a-fen").isLeft shouldBe true
      }

      "return Left for empty string" in {
        parser.parse("").isLeft shouldBe true
      }

      "return Left for FEN with wrong number of fields" in {
        parser.parse("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w").isLeft shouldBe true
      }
    }
