package chess.model

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

class SquareSpec extends AnyWordSpec with Matchers:

  // ── Square.fromIndices ───────────────────────────────────────────────────

  "Square.fromIndices" should {

    "return Some for valid file and rank indices" in {
      Square.fromIndices(0, 0) shouldBe Some(Square(File.A, Rank.R1))
    }

    "return Some for max valid indices (7,7)" in {
      Square.fromIndices(7, 7) shouldBe Some(Square(File.H, Rank.R8))
    }

    "return Some for mid-board square e4 (4,3)" in {
      Square.fromIndices(4, 3) shouldBe Some(Square(File.E, Rank.R4))
    }

    "return None for negative file index" in {
      Square.fromIndices(-1, 0) shouldBe None
    }

    "return None for file index out of range (8)" in {
      Square.fromIndices(8, 0) shouldBe None
    }

    "return None for negative rank index" in {
      Square.fromIndices(0, -1) shouldBe None
    }

    "return None for rank index out of range (8)" in {
      Square.fromIndices(0, 8) shouldBe None
    }

    "return None when both indices are out of range" in {
      Square.fromIndices(9, 9) shouldBe None
    }
  }

  // ── Square.fromString ────────────────────────────────────────────────────

  "Square.fromString" should {

    "parse lowercase 'e4'" in {
      Square.fromString("e4") shouldBe Some(Square(File.E, Rank.R4))
    }

    "parse uppercase 'A1'" in {
      Square.fromString("A1") shouldBe Some(Square(File.A, Rank.R1))
    }

    "parse 'h8' correctly" in {
      Square.fromString("h8") shouldBe Some(Square(File.H, Rank.R8))
    }

    "return None for empty string" in {
      Square.fromString("") shouldBe None
    }

    "return None for single character" in {
      Square.fromString("e") shouldBe None
    }

    "return None for invalid file letter" in {
      Square.fromString("z4") shouldBe None
    }

    "return None for invalid rank digit (0)" in {
      Square.fromString("e0") shouldBe None
    }

    "return None for invalid rank digit (9)" in {
      Square.fromString("e9") shouldBe None
    }

    "return None for non-numeric rank" in {
      Square.fromString("ex") shouldBe None
    }

    "return None for null" in {
      Square.fromString(null) shouldBe None
    }
  }

  // ── Square.toString ──────────────────────────────────────────────────────

  "Square.toString" should {

    "produce 'e4' for Square(File.E, Rank.R4)" in {
      Square(File.E, Rank.R4).toString shouldBe "e4"
    }

    "produce 'a1' for Square(File.A, Rank.R1)" in {
      Square(File.A, Rank.R1).toString shouldBe "a1"
    }

    "produce 'h8' for Square(File.H, Rank.R8)" in {
      Square(File.H, Rank.R8).toString shouldBe "h8"
    }

    "use lowercase file letter" in {
      Square(File.B, Rank.R3).toString should startWith("b")
    }
  }

  // ── fileIdx / rankIdx ────────────────────────────────────────────────────

  "Square indices" should {

    "have fileIdx 0 for File.A" in {
      Square(File.A, Rank.R1).fileIdx shouldBe 0
    }

    "have fileIdx 7 for File.H" in {
      Square(File.H, Rank.R1).fileIdx shouldBe 7
    }

    "have rankIdx 0 for Rank.R1" in {
      Square(File.A, Rank.R1).rankIdx shouldBe 0
    }

    "have rankIdx 7 for Rank.R8" in {
      Square(File.A, Rank.R8).rankIdx shouldBe 7
    }
  }
