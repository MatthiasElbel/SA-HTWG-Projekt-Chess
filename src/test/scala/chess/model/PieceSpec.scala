package chess.model

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

class PieceSpec extends AnyWordSpec with Matchers:

  "Piece.symbol" should {

    "return the correct unicode symbol for all White pieces" in {
      Piece(Role.King,   Color.White).symbol shouldBe "♔"
      Piece(Role.Queen,  Color.White).symbol shouldBe "♕"
      Piece(Role.Rook,   Color.White).symbol shouldBe "♖"
      Piece(Role.Bishop, Color.White).symbol shouldBe "♗"
      Piece(Role.Knight, Color.White).symbol shouldBe "♘"
      Piece(Role.Pawn,   Color.White).symbol shouldBe "♙"
    }

    "return the correct unicode symbol for all Black pieces" in {
      Piece(Role.King,   Color.Black).symbol shouldBe "♚"
      Piece(Role.Queen,  Color.Black).symbol shouldBe "♛"
      Piece(Role.Rook,   Color.Black).symbol shouldBe "♜"
      Piece(Role.Bishop, Color.Black).symbol shouldBe "♝"
      Piece(Role.Knight, Color.Black).symbol shouldBe "♞"
      Piece(Role.Pawn,   Color.Black).symbol shouldBe "♟"
    }
  }

  "Piece.letter" should {

    "return 'K' for King regardless of color" in {
      Piece(Role.King,   Color.White).letter shouldBe 'K'
      Piece(Role.King,   Color.Black).letter shouldBe 'K'
    }

    "return 'Q' for Queen" in {
      Piece(Role.Queen,  Color.White).letter shouldBe 'Q'
      Piece(Role.Queen,  Color.Black).letter shouldBe 'Q'
    }

    "return 'R' for Rook" in {
      Piece(Role.Rook,   Color.White).letter shouldBe 'R'
      Piece(Role.Rook,   Color.Black).letter shouldBe 'R'
    }

    "return 'B' for Bishop" in {
      Piece(Role.Bishop, Color.White).letter shouldBe 'B'
      Piece(Role.Bishop, Color.Black).letter shouldBe 'B'
    }

    "return 'N' for Knight" in {
      Piece(Role.Knight, Color.White).letter shouldBe 'N'
      Piece(Role.Knight, Color.Black).letter shouldBe 'N'
    }

    "return 'P' for Pawn" in {
      Piece(Role.Pawn,   Color.White).letter shouldBe 'P'
      Piece(Role.Pawn,   Color.Black).letter shouldBe 'P'
    }
  }

  "Piece equality" should {

    "treat two pieces with the same role and color as equal" in {
      Piece(Role.Knight, Color.White) shouldBe Piece(Role.Knight, Color.White)
    }

    "treat pieces with different roles as not equal" in {
      Piece(Role.Knight, Color.White) should not be Piece(Role.Bishop, Color.White)
    }

    "treat pieces with different colors as not equal" in {
      Piece(Role.Knight, Color.White) should not be Piece(Role.Knight, Color.Black)
    }
  }
