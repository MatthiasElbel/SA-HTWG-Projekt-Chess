package chess.model

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

class MoveSpec extends AnyWordSpec with Matchers:

  val e2 = Square(File.E, Rank.R2)
  val e4 = Square(File.E, Rank.R4)
  val a7 = Square(File.A, Rank.R7)
  val a8 = Square(File.A, Rank.R8)

  "Move.toString" should {

    "produce 'e2e4' for a normal move without promotion" in {
      Move(e2, e4).toString shouldBe "e2e4"
    }

    "produce 'a7a8Q' for Queen promotion" in {
      Move(a7, a8, Some(Role.Queen)).toString shouldBe "a7a8Q"
    }

    "produce 'a7a8R' for Rook promotion" in {
      Move(a7, a8, Some(Role.Rook)).toString shouldBe "a7a8R"
    }

    "produce 'a7a8B' for Bishop promotion" in {
      Move(a7, a8, Some(Role.Bishop)).toString shouldBe "a7a8B"
    }

    "produce 'a7a8N' for Knight promotion" in {
      Move(a7, a8, Some(Role.Knight)).toString shouldBe "a7a8N"
    }

    "produce empty promotion suffix when promotion is None" in {
      Move(e2, e4, None).toString shouldBe "e2e4"
    }

    "produce empty string suffix for Pawn promotion role (edge-case branch)" in {
      // The _ branch in promotion match maps Pawn to "" — should not appear in practice
      // but the code handles it
      Move(a7, a8, Some(Role.Pawn)).toString shouldBe "a7a8"
    }
  }

  "Move equality" should {

    "be equal for same from/to without promotion" in {
      Move(e2, e4) shouldBe Move(e2, e4)
    }

    "differ when promotion differs" in {
      Move(a7, a8, Some(Role.Queen)) should not be Move(a7, a8, Some(Role.Rook))
    }

    "differ when squares differ" in {
      Move(e2, e4) should not be Move(e2, Square(File.E, Rank.R3))
    }
  }
