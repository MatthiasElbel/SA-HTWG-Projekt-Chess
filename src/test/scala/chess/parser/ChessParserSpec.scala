package chess.parser

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers
import chess.model.*

class ChessParserSpec extends AnyWordSpec with Matchers:

  val parser = new ChessParser()

  // ── parseInput success paths ──────────────────────────────────────────────

  "ChessParser.parseInput" should {

    "parse a simple coordinate move 'e2e4'" in {
      parser.parseInput("e2e4") shouldBe Right(Right(Move(Square(File.E, Rank.R2), Square(File.E, Rank.R4))))
    }

    "parse a coordinate move 'a1h8'" in {
      parser.parseInput("a1h8") shouldBe Right(Right(Move(Square(File.A, Rank.R1), Square(File.H, Rank.R8))))
    }

    "parse Queen promotion 'a7a8Q'" in {
      parser.parseInput("a7a8Q") shouldBe Right(Right(Move(Square(File.A, Rank.R7), Square(File.A, Rank.R8), Some(Role.Queen))))
    }

    "parse Rook promotion 'a7a8R'" in {
      parser.parseInput("a7a8R") shouldBe Right(Right(Move(Square(File.A, Rank.R7), Square(File.A, Rank.R8), Some(Role.Rook))))
    }

    "parse Bishop promotion 'a7a8B'" in {
      parser.parseInput("a7a8B") shouldBe Right(Right(Move(Square(File.A, Rank.R7), Square(File.A, Rank.R8), Some(Role.Bishop))))
    }

    "parse Knight promotion 'a7a8N'" in {
      parser.parseInput("a7a8N") shouldBe Right(Right(Move(Square(File.A, Rank.R7), Square(File.A, Rank.R8), Some(Role.Knight))))
    }

    "parse lowercase Queen promotion 'a7a8q'" in {
      parser.parseInput("a7a8q") shouldBe Right(Right(Move(Square(File.A, Rank.R7), Square(File.A, Rank.R8), Some(Role.Queen))))
    }

    "parse lowercase Rook promotion 'a7a8r'" in {
      parser.parseInput("a7a8r") shouldBe Right(Right(Move(Square(File.A, Rank.R7), Square(File.A, Rank.R8), Some(Role.Rook))))
    }

    "parse lowercase Bishop promotion 'a7a8b'" in {
      parser.parseInput("a7a8b") shouldBe Right(Right(Move(Square(File.A, Rank.R7), Square(File.A, Rank.R8), Some(Role.Bishop))))
    }

    "parse lowercase Knight promotion 'a7a8n'" in {
      parser.parseInput("a7a8n") shouldBe Right(Right(Move(Square(File.A, Rank.R7), Square(File.A, Rank.R8), Some(Role.Knight))))
    }

    "parse promotion with '=' separator 'a7a8=Q'" in {
      parser.parseInput("a7a8=Q") shouldBe Right(Right(Move(Square(File.A, Rank.R7), Square(File.A, Rank.R8), Some(Role.Queen))))
    }

    "parse piece shorthand 'Nf3'" in {
      parser.parseInput("Nf3") shouldBe Right(Left(PieceMoveHint(Role.Knight, Square(File.F, Rank.R3))))
    }

    "parse piece shorthand 'Qd4'" in {
      parser.parseInput("Qd4") shouldBe Right(Left(PieceMoveHint(Role.Queen, Square(File.D, Rank.R4))))
    }

    "parse piece shorthand 'Rb1'" in {
      parser.parseInput("Rb1") shouldBe Right(Left(PieceMoveHint(Role.Rook, Square(File.B, Rank.R1))))
    }

    "parse piece shorthand 'Bc4'" in {
      parser.parseInput("Bc4") shouldBe Right(Left(PieceMoveHint(Role.Bishop, Square(File.C, Rank.R4))))
    }

    "parse piece shorthand 'Ke2'" in {
      parser.parseInput("Ke2") shouldBe Right(Left(PieceMoveHint(Role.King, Square(File.E, Rank.R2))))
    }

    "parse full piece move 'Nb1c3'" in {
      parser.parseInput("Nb1c3") shouldBe Right(Right(Move(Square(File.B, Rank.R1), Square(File.C, Rank.R3))))
    }

    "parse full piece move 'Kg1f1'" in {
      parser.parseInput("Kg1f1") shouldBe Right(Right(Move(Square(File.G, Rank.R1), Square(File.F, Rank.R1))))
    }

    "trim leading and trailing whitespace" in {
      parser.parseInput("  e2e4  ") shouldBe Right(Right(Move(Square(File.E, Rank.R2), Square(File.E, Rank.R4))))
    }
  }

  // ── parseInput failure paths ──────────────────────────────────────────────

  "ChessParser.parseInput on invalid input" should {

    "return Left for completely unparseable input" in {
      parser.parseInput("nonsense").isLeft shouldBe true
    }

    "return Left for empty string" in {
      parser.parseInput("").isLeft shouldBe true
    }

    "return Left for partial move 'e2'" in {
      parser.parseInput("e2").isLeft shouldBe true
    }

    "return Left for out-of-range rank 'e9e5'" in {
      parser.parseInput("e9e5").isLeft shouldBe true
    }

    "return Left for invalid file letter 'z2e4'" in {
      parser.parseInput("z2e4").isLeft shouldBe true
    }

    "return Left for invalid piece prefix '!f3'" in {
      parser.parseInput("!f3").isLeft shouldBe true
    }

    "include input in error message" in {
      val err = parser.parseInput("badInput!!!")
      err.isLeft shouldBe true
      err.left.toOption.get should include("badInput!!!")
    }
  }

  // ── individual sub-parsers ────────────────────────────────────────────────

  "ChessParser sub-parsers" should {

    "parse all valid files a-h" in {
      File.values.foreach { f =>
        val input = s"${f.toString.toLowerCase}4e5"
        parser.parseInput(input) should not be Symbol("left")
      }
    }

    "parse all valid ranks 1-8" in {
      (1 to 8).foreach { r =>
        val input = s"e${r}e4"
        // e.g. "e4e4" might be a no-op but should parse
        parser.parseInput(input) should not be Symbol("left")
      }
    }
  }
