package chess.parser.peng

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers
import chess.model.*
import chess.parser.BoardNotationParser

class PengParserSpec extends AnyWordSpec with Matchers:

  // Expected PENG string for Board.initial (serializer output)
  // W: white pieces sorted file asc, rank asc; B: black same
  // Pieces sorted by (rankIdx asc, fileIdx asc): rank 1/2 for white (0,1), rank 7/8 for black (6,7)
  val initialPeng =
    "W:Ra1 Nb1 Bc1 Qd1 Ke1 Bf1 Ng1 Rh1 Pa2 Pb2 Pc2 Pd2 Pe2 Pf2 Pg2 Ph2 | " +
    "B:Pa7 Pb7 Pc7 Pd7 Pe7 Pf7 Pg7 Ph7 Ra8 Nb8 Bc8 Qd8 Ke8 Bf8 Ng8 Rh8 | " +
    "t:w | c:KQkq | e:- | h:0 | f:1"

  val kingsOnlyPeng = "W:Ke1 | B:Ke8 | t:w | c:- | e:- | h:0 | f:1"

  val blackTurnPeng =
    "W:Ra1 Nb1 Bc1 Qd1 Ke1 Bf1 Ng1 Rh1 Pa2 Pb2 Pc2 Pd2 Pe2 Pf2 Pg2 Ph2 | " +
    "B:Pa7 Pb7 Pc7 Pd7 Pe7 Pf7 Pg7 Ph7 Ra8 Nb8 Bc8 Qd8 Ke8 Bf8 Ng8 Rh8 | " +
    "t:b | c:KQkq | e:- | h:0 | f:1"

  // All 3 parser implementations
  val parsers: List[(String, BoardNotationParser)] = List(
    "CombinatorPengParser" -> CombinatorPengParser(),
    "FastParsePengParser"  -> FastParsePengParser(),
    "RegexPengParser"      -> RegexPengParser()
  )

  for (name, parser) <- parsers do

    s"$name" should {

      // ── Serialize ────────────────────────────────────────────────────────

      "serialize Board.initial to expected PENG string" in {
        parser.serialize(Board.initial) shouldBe initialPeng
      }

      "serialize — white turn as 't:w'" in {
        parser.serialize(Board.initial) should include("t:w")
      }

      "serialize — black turn as 't:b'" in {
        val blackBoard = Board.initial.copy(currentPlayer = Color.Black)
        parser.serialize(blackBoard) should include("t:b")
      }

      "serialize — full castling rights as 'c:KQkq'" in {
        parser.serialize(Board.initial) should include("c:KQkq")
      }

      "serialize — no castling rights as 'c:-'" in {
        val noCastle = Board.initial.copy(castlingRights = CastlingRights(false, false, false, false))
        parser.serialize(noCastle) should include("c:-")
      }

      "serialize — partial castling rights Kq" in {
        val partial = Board.initial.copy(castlingRights =
          CastlingRights(whiteKingside = true, whiteQueenside = false,
                         blackKingside = false, blackQueenside = true))
        parser.serialize(partial) should include("c:Kq")
      }

      "serialize — en passant target as 'e:e3'" in {
        val epBoard = Board.initial.copy(enPassantTarget = Some(Square(File.E, Rank.R3)))
        parser.serialize(epBoard) should include("e:e3")
      }

      "serialize — no en passant as 'e:-'" in {
        parser.serialize(Board.initial) should include("e:-")
      }

      "serialize — halfmove clock as 'h:0'" in {
        parser.serialize(Board.initial) should include("h:0")
      }

      "serialize — fullmove number as 'f:1'" in {
        parser.serialize(Board.initial) should include("f:1")
      }

      "serialize — kings-only board" in {
        val board = Board(
          pieces        = Map(
            Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
            Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black),
          ),
          currentPlayer   = Color.White,
          enPassantTarget = None,
          castlingRights  = CastlingRights(false, false, false, false),
          halfMoveClock   = 0,
          fullMoveNumber  = 1
        )
        parser.serialize(board) shouldBe kingsOnlyPeng
      }

      // ── Parse ─────────────────────────────────────────────────────────────

      "parse Board.initial PENG back to Board.initial" in {
        parser.parse(initialPeng) shouldBe Right(Board.initial)
      }

      "parse — white to move" in {
        parser.parse(initialPeng).map(_.currentPlayer) shouldBe Right(Color.White)
      }

      "parse — black to move" in {
        parser.parse(blackTurnPeng).map(_.currentPlayer) shouldBe Right(Color.Black)
      }

      "parse — full castling rights" in {
        val rights = parser.parse(initialPeng).map(_.castlingRights).toOption.get
        rights.whiteKingside  shouldBe true
        rights.whiteQueenside shouldBe true
        rights.blackKingside  shouldBe true
        rights.blackQueenside shouldBe true
      }

      "parse — no castling rights" in {
        val rights = parser.parse(kingsOnlyPeng).map(_.castlingRights).toOption.get
        rights.whiteKingside  shouldBe false
        rights.whiteQueenside shouldBe false
        rights.blackKingside  shouldBe false
        rights.blackQueenside shouldBe false
      }

      "parse — no en passant" in {
        parser.parse(initialPeng).map(_.enPassantTarget) shouldBe Right(None)
      }

      "parse — en passant target" in {
        val peng = initialPeng.replace("e:-", "e:e3")
        parser.parse(peng).map(_.enPassantTarget) shouldBe Right(Some(Square(File.E, Rank.R3)))
      }

      "parse — halfmove clock" in {
        parser.parse(initialPeng).map(_.halfMoveClock) shouldBe Right(0)
      }

      "parse — fullmove number" in {
        parser.parse(initialPeng).map(_.fullMoveNumber) shouldBe Right(1)
      }

      "parse — non-zero clocks" in {
        val peng = initialPeng.replace("h:0", "h:15").replace("f:1", "f:8")
        val board = parser.parse(peng).toOption.get
        board.halfMoveClock  shouldBe 15
        board.fullMoveNumber shouldBe 8
      }

      "parse — white king on e1" in {
        val board = parser.parse(initialPeng).toOption.get
        board.pieceAt(Square(File.E, Rank.R1)) shouldBe Some(Piece(Role.King, Color.White))
      }

      "parse — black queen on d8" in {
        val board = parser.parse(initialPeng).toOption.get
        board.pieceAt(Square(File.D, Rank.R8)) shouldBe Some(Piece(Role.Queen, Color.Black))
      }

      "parse — all white pawns on rank 2" in {
        val board = parser.parse(initialPeng).toOption.get
        File.values.foreach { f =>
          board.pieceAt(Square(f, Rank.R2)) shouldBe Some(Piece(Role.Pawn, Color.White))
        }
      }

      "parse — all black pawns on rank 7" in {
        val board = parser.parse(initialPeng).toOption.get
        File.values.foreach { f =>
          board.pieceAt(Square(f, Rank.R7)) shouldBe Some(Piece(Role.Pawn, Color.Black))
        }
      }

      "parse — kings-only board" in {
        val board = parser.parse(kingsOnlyPeng).toOption.get
        board.pieces.size shouldBe 2
        board.pieceAt(Square(File.E, Rank.R1)) shouldBe Some(Piece(Role.King, Color.White))
        board.pieceAt(Square(File.E, Rank.R8)) shouldBe Some(Piece(Role.King, Color.Black))
      }

      // ── Round-trip ───────────────────────────────────────────────────────

      "round-trip: serialize(Board.initial) → parse → Board.initial" in {
        val peng  = parser.serialize(Board.initial)
        parser.parse(peng) shouldBe Right(Board.initial)
      }

      "round-trip: parse → serialize → parse gives same board" in {
        val board1 = parser.parse(initialPeng).toOption.get
        val peng   = parser.serialize(board1)
        val board2 = parser.parse(peng).toOption.get
        board2 shouldBe board1
      }

      "round-trip: kings-only board" in {
        val board = parser.parse(kingsOnlyPeng).toOption.get
        val peng  = parser.serialize(board)
        parser.parse(peng) shouldBe Right(board)
      }

      // ── All parsers produce identical results ─────────────────────────────

      s"$name parse(initialPeng) equals CombinatorPengParser result" in {
        val reference = CombinatorPengParser().parse(initialPeng)
        parser.parse(initialPeng) shouldBe reference
      }

      // ── Error handling ────────────────────────────────────────────────────

      "return Left for completely invalid input" in {
        parser.parse("not-peng-at-all").isLeft shouldBe true
      }

      "return Left for empty string" in {
        parser.parse("").isLeft shouldBe true
      }

      "return Left for PENG missing a required section" in {
        parser.parse("W:Ke1 | B:Ke8").isLeft shouldBe true
      }

      "return Left for invalid piece notation" in {
        parser.parse("W:Xe1 | B:Ke8 | t:w | c:- | e:- | h:0 | f:1").isLeft shouldBe true
      }
    }
