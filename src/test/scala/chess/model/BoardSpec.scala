package chess.model

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

class BoardSpec extends AnyWordSpec with Matchers:

  // Use the standard initial board as the fixture for most tests
  private val board = Board.initial

  // A square that is always empty in the initial position
  private val emptySquare = Square(File.E, Rank.R4)

  // White king is at e1 in the initial position
  private val e1 = Square(File.E, Rank.R1)

  // Black king is at e8
  private val e8 = Square(File.E, Rank.R8)

  // A white pawn on e2
  private val e2 = Square(File.E, Rank.R2)

  "Board.initial" should {

    "start with White to move" in {
      board.currentPlayer shouldBe Color.White
    }

    "have no en-passant target square" in {
      board.enPassantTarget shouldBe None
    }

    "have all castling rights enabled" in {
      board.castlingRights shouldBe CastlingRights(
        whiteKingside  = true,
        whiteQueenside = true,
        blackKingside  = true,
        blackQueenside = true
      )
    }

    "have halfMoveClock set to 0" in {
      board.halfMoveClock shouldBe 0
    }

    "have fullMoveNumber set to 1" in {
      board.fullMoveNumber shouldBe 1
    }

    "contain exactly 32 pieces" in {
      board.pieces.size shouldBe 32
    }

    "have a White King on e1" in {
      board.pieceAt(e1) shouldBe Some(Piece(Role.King, Color.White))
    }

    "have a Black King on e8" in {
      board.pieceAt(e8) shouldBe Some(Piece(Role.King, Color.Black))
    }

    "have a White Queen on d1" in {
      board.pieceAt(Square(File.D, Rank.R1)) shouldBe Some(Piece(Role.Queen, Color.White))
    }

    "have a Black Queen on d8" in {
      board.pieceAt(Square(File.D, Rank.R8)) shouldBe Some(Piece(Role.Queen, Color.Black))
    }

    "have White Rooks on a1 and h1" in {
      board.pieceAt(Square(File.A, Rank.R1)) shouldBe Some(Piece(Role.Rook, Color.White))
      board.pieceAt(Square(File.H, Rank.R1)) shouldBe Some(Piece(Role.Rook, Color.White))
    }

    "have Black Rooks on a8 and h8" in {
      board.pieceAt(Square(File.A, Rank.R8)) shouldBe Some(Piece(Role.Rook, Color.Black))
      board.pieceAt(Square(File.H, Rank.R8)) shouldBe Some(Piece(Role.Rook, Color.Black))
    }

    "have 8 white pawns on rank 2" in {
      val whitePawns = File.values.toList.map(f => board.pieceAt(Square(f, Rank.R2)))
      whitePawns.flatten should have size 8
      whitePawns.flatten.forall(_ == Piece(Role.Pawn, Color.White)) shouldBe true
    }

    "have 8 black pawns on rank 7" in {
      val blackPawns = File.values.toList.map(f => board.pieceAt(Square(f, Rank.R7)))
      blackPawns.flatten should have size 8
      blackPawns.flatten.forall(_ == Piece(Role.Pawn, Color.Black)) shouldBe true
    }
  }

  "Board.pieceAt" should {

    "return Some(piece) for an occupied square" in {
      board.pieceAt(e1) shouldBe Some(Piece(Role.King, Color.White))
    }

    "return None for an empty square" in {
      board.pieceAt(emptySquare) shouldBe None
    }
  }

  "Board.isOccupied" should {

    "return true for an occupied square" in {
      board.isOccupied(e1) shouldBe true
    }

    "return false for an empty square" in {
      board.isOccupied(emptySquare) shouldBe false
    }
  }

  "Board.isOccupiedBy" should {

    "return true when the square contains a piece of the given color" in {
      board.isOccupiedBy(e1, Color.White) shouldBe true
    }

    "return false when the square contains a piece of the opposite color" in {
      board.isOccupiedBy(e1, Color.Black) shouldBe false
    }

    "return false for an empty square regardless of color" in {
      board.isOccupiedBy(emptySquare, Color.White) shouldBe false
      board.isOccupiedBy(emptySquare, Color.Black) shouldBe false
    }
  }

  "Board.isEnemy" should {

    "return true when the square contains a piece of the opposite color" in {
      // e1 has White King; asking from Black's perspective → it is an enemy
      board.isEnemy(e1, Color.Black) shouldBe true
    }

    "return false when the square contains a friendly piece" in {
      // e1 has White King; asking from White's perspective → not an enemy
      board.isEnemy(e1, Color.White) shouldBe false
    }

    "return false for an empty square regardless of color" in {
      board.isEnemy(emptySquare, Color.White) shouldBe false
      board.isEnemy(emptySquare, Color.Black) shouldBe false
    }
  }
