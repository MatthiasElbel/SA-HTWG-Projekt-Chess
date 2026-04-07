package chess.model

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

class CastlingRightsSpec extends AnyWordSpec with Matchers:

  val full = CastlingRights()   // all true

  // ── disableAll ───────────────────────────────────────────────────────────

  "CastlingRights.disableAll" should {

    "disable both white castling rights" in {
      val r = full.disableAll(Color.White)
      r.whiteKingside  shouldBe false
      r.whiteQueenside shouldBe false
    }

    "leave black castling rights unchanged when disabling White" in {
      val r = full.disableAll(Color.White)
      r.blackKingside  shouldBe true
      r.blackQueenside shouldBe true
    }

    "disable both black castling rights" in {
      val r = full.disableAll(Color.Black)
      r.blackKingside  shouldBe false
      r.blackQueenside shouldBe false
    }

    "leave white castling rights unchanged when disabling Black" in {
      val r = full.disableAll(Color.Black)
      r.whiteKingside  shouldBe true
      r.whiteQueenside shouldBe true
    }
  }

  // ── disableKingside ──────────────────────────────────────────────────────

  "CastlingRights.disableKingside" should {

    "disable white kingside only" in {
      val r = full.disableKingside(Color.White)
      r.whiteKingside  shouldBe false
      r.whiteQueenside shouldBe true
      r.blackKingside  shouldBe true
    }

    "disable black kingside only" in {
      val r = full.disableKingside(Color.Black)
      r.blackKingside  shouldBe false
      r.blackQueenside shouldBe true
      r.whiteKingside  shouldBe true
    }
  }

  // ── disableQueenside ─────────────────────────────────────────────────────

  "CastlingRights.disableQueenside" should {

    "disable white queenside only" in {
      val r = full.disableQueenside(Color.White)
      r.whiteQueenside shouldBe false
      r.whiteKingside  shouldBe true
      r.blackQueenside shouldBe true
    }

    "disable black queenside only" in {
      val r = full.disableQueenside(Color.Black)
      r.blackQueenside shouldBe false
      r.blackKingside  shouldBe true
      r.whiteQueenside shouldBe true
    }
  }

  // ── kingside ─────────────────────────────────────────────────────────────

  "CastlingRights.kingside" should {

    "return true for White when whiteKingside is true" in {
      full.kingside(Color.White) shouldBe true
    }

    "return false for White when whiteKingside is false" in {
      full.disableKingside(Color.White).kingside(Color.White) shouldBe false
    }

    "return true for Black when blackKingside is true" in {
      full.kingside(Color.Black) shouldBe true
    }

    "return false for Black when blackKingside is false" in {
      full.disableKingside(Color.Black).kingside(Color.Black) shouldBe false
    }
  }

  // ── queenside ────────────────────────────────────────────────────────────

  "CastlingRights.queenside" should {

    "return true for White when whiteQueenside is true" in {
      full.queenside(Color.White) shouldBe true
    }

    "return false for White when whiteQueenside is false" in {
      full.disableQueenside(Color.White).queenside(Color.White) shouldBe false
    }

    "return true for Black when blackQueenside is true" in {
      full.queenside(Color.Black) shouldBe true
    }

    "return false for Black when blackQueenside is false" in {
      full.disableQueenside(Color.Black).queenside(Color.Black) shouldBe false
    }
  }
