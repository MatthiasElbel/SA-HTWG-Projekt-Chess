package chess.model

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

class TypesSpec extends AnyWordSpec with Matchers:

  "Color.opposite" should {

    "return Black when called on White" in {
      Color.White.opposite shouldBe Color.Black
    }

    "return White when called on Black" in {
      Color.Black.opposite shouldBe Color.White
    }
  }

  "Color enum" should {

    "contain exactly White and Black" in {
      Color.values.toList shouldBe List(Color.White, Color.Black)
    }
  }

  "Role enum" should {

    "contain all six piece roles" in {
      val roles = Role.values.toSet
      roles should contain(Role.King)
      roles should contain(Role.Queen)
      roles should contain(Role.Rook)
      roles should contain(Role.Bishop)
      roles should contain(Role.Knight)
      roles should contain(Role.Pawn)
    }

    "have exactly six members" in {
      Role.values.length shouldBe 6
    }
  }

  "File enum" should {

    "contain all eight files A through H" in {
      val files = File.values.toList
      files shouldBe List(File.A, File.B, File.C, File.D, File.E, File.F, File.G, File.H)
    }

    "have exactly eight members" in {
      File.values.length shouldBe 8
    }
  }

  "Rank enum" should {

    "contain all eight ranks R1 through R8" in {
      val ranks = Rank.values.toList
      ranks shouldBe List(Rank.R1, Rank.R2, Rank.R3, Rank.R4, Rank.R5, Rank.R6, Rank.R7, Rank.R8)
    }

    "have exactly eight members" in {
      Rank.values.length shouldBe 8
    }
  }
