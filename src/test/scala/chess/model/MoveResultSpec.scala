package chess.model

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

class MoveResultSpec extends AnyWordSpec with Matchers:

  // helpers
  val e2 = Square(File.E, Rank.R2)
  val e4 = Square(File.E, Rank.R4)
  val e7 = Square(File.E, Rank.R7)
  val a7 = Square(File.A, Rank.R7)
  val a8 = Square(File.A, Rank.R8)
  val sampleMove       = Move(e2, e4)
  val sampleCandidates = List(Move(e2, e4), Move(Square(File.D, Rank.R2), e4))

  // ── MoveSuccess ──────────────────────────────────────────────────────────

  "MoveSuccess" should {

    "report isSuccess as true" in {
      MoveSuccess(42).isSuccess shouldBe true
    }

    "report isFailure as false" in {
      MoveSuccess(42).isFailure shouldBe false
    }

    "expose its value" in {
      MoveSuccess("ok").value shouldBe "ok"
    }

    "map over the value" in {
      MoveSuccess(2).map(_ * 3) shouldBe MoveSuccess(6)
    }

    "flatMap into another MoveSuccess" in {
      MoveSuccess(2).flatMap(n => MoveSuccess(n + 1)) shouldBe MoveSuccess(3)
    }

    "flatMap into a MoveFailure" in {
      val err = IllegalMove(sampleMove)
      MoveSuccess(2).flatMap(_ => MoveFailure(err)) shouldBe MoveFailure(err)
    }

    "satisfy withFilter when predicate is true" in {
      // used in for-comprehensions: should pass through
      val result = for
        n <- MoveSuccess(5)
        if n > 0
      yield n
      result shouldBe MoveSuccess(5)
    }

    "become MoveFailure when withFilter predicate is false" in {
      val result = for
        n <- MoveSuccess(-1)
        if n > 0
      yield n
      result.isFailure shouldBe true
    }

    "convert to Right via toEither" in {
      MoveSuccess(99).toEither shouldBe Right(99)
    }

    "convert to Some via toOption" in {
      MoveSuccess("x").toOption shouldBe Some("x")
    }

    "obey functor identity law: map(id) == id" in {
      val r = MoveSuccess(7)
      r.map(identity) shouldBe r
    }

    "obey functor composition law: map(f andThen g) == map(f).map(g)" in {
      val r = MoveSuccess(3)
      val f = (n: Int) => n * 2
      val g = (n: Int) => n + 1
      r.map(f andThen g) shouldBe r.map(f).map(g)
    }

    "obey monad left identity: pure(a).flatMap(f) == f(a)" in {
      val f = (n: Int) => MoveSuccess(n * 10)
      MoveSuccess(4).flatMap(f) shouldBe f(4)
    }

    "obey monad right identity: m.flatMap(pure) == m" in {
      val m = MoveSuccess(5)
      m.flatMap(MoveSuccess.apply) shouldBe m
    }

    "support for-comprehension chaining" in {
      val result = for
        a <- MoveSuccess(2)
        b <- MoveSuccess(3)
      yield a + b
      result shouldBe MoveSuccess(5)
    }
  }

  // ── MoveFailure ──────────────────────────────────────────────────────────

  "MoveFailure" should {

    "report isSuccess as false" in {
      MoveFailure(IllegalMove(sampleMove)).isSuccess shouldBe false
    }

    "report isFailure as true" in {
      MoveFailure(IllegalMove(sampleMove)).isFailure shouldBe true
    }

    "expose its error" in {
      val err = ParseError("xyz")
      MoveFailure(err).error shouldBe err
    }

    "not apply map — return itself unchanged" in {
      val failure = MoveFailure(IllegalMove(sampleMove))
      failure.map(_ => 999) shouldBe failure
    }

    "not apply flatMap — return itself unchanged" in {
      val failure = MoveFailure(AmbiguousMove(sampleCandidates))
      failure.flatMap(_ => MoveSuccess(1)) shouldBe failure
    }

    "convert to Left via toEither" in {
      val err = IllegalMove(sampleMove)
      MoveFailure(err).toEither shouldBe Left(err)
    }

    "convert to None via toOption" in {
      MoveFailure(ParseError("bad")).toOption shouldBe None
    }

    "short-circuit a for-comprehension" in {
      val err    = IllegalMove(sampleMove)
      val result = for
        _ <- MoveFailure(err): MoveResult[Int]
        b <- MoveSuccess(42)
      yield b
      result shouldBe MoveFailure(err)
    }

    "withFilter on MoveFailure returns itself (for-comprehension guard on failure)" in {
      val err    = ParseError("x")
      val failure: MoveResult[Int] = MoveFailure(err)
      val result = for
        n <- failure
        if n > 0
      yield n
      result shouldBe MoveFailure(err)
    }
  }

  // ── MoveError subtypes ───────────────────────────────────────────────────

  "IllegalMove" should {

    "carry the illegal move" in {
      IllegalMove(sampleMove).move shouldBe sampleMove
    }

    "produce a non-empty message" in {
      IllegalMove(sampleMove).message should not be empty
    }

    "include the move string in the message" in {
      IllegalMove(sampleMove).message should include("e2e4")
    }
  }

  "AmbiguousMove" should {

    "carry the candidate moves" in {
      AmbiguousMove(sampleCandidates).candidates shouldBe sampleCandidates
    }

    "produce a non-empty message" in {
      AmbiguousMove(sampleCandidates).message should not be empty
    }

    "include candidate count or squares in message" in {
      val msg = AmbiguousMove(sampleCandidates).message
      msg should (include("e2") or include("2"))
    }
  }

  "ParseError" should {

    "carry the raw input string" in {
      ParseError("garbage").input shouldBe "garbage"
    }

    "produce a non-empty message" in {
      ParseError("garbage").message should not be empty
    }

    "include the bad input in the message" in {
      ParseError("garbage").message should include("garbage")
    }
  }

  "PromotionError" should {

    "carry the attempted promotion role" in {
      val pMove = Move(a7, a8, Some(Role.Pawn))
      PromotionError(pMove).move shouldBe pMove
    }

    "produce a non-empty message" in {
      PromotionError(Move(a7, a8, Some(Role.Pawn))).message should not be empty
    }
  }

  // ── MoveResult companion ─────────────────────────────────────────────────

  "MoveResult.fromEither" should {

    "wrap Right as MoveSuccess" in {
      MoveResult.fromEither(Right(Board.initial)) shouldBe MoveSuccess(Board.initial)
    }

    "wrap Left as MoveFailure with ParseError" in {
      val result = MoveResult.fromEither(Left("bad input"))
      result.isFailure shouldBe true
    }
  }

  // ── MoveValidator integration ────────────────────────────────────────────

  "MoveValidator.applyMove" should {

    "return MoveSuccess with new board for a legal move" in {
      val board  = Board.initial
      val move   = Move(e2, e4)
      val result = MoveValidator.applyMove(board, move)
      result.isSuccess shouldBe true
      result.toOption.map(_.pieceAt(e4)) shouldBe Some(Some(Piece(Role.Pawn, Color.White)))
    }

    "return MoveFailure with IllegalMove for an illegal move" in {
      val board  = Board.initial
      val move   = Move(e2, Square(File.E, Rank.R6))   // pawn can't jump 4 squares
      val result = MoveValidator.applyMove(board, move)
      result shouldBe MoveFailure(IllegalMove(move))
    }

    "return MoveFailure for moving into occupied-by-own-piece square" in {
      val board  = Board.initial
      val move   = Move(e2, Square(File.D, Rank.R2))   // white pawn to white pawn square
      MoveValidator.applyMove(board, move).isFailure shouldBe true
    }

    "chain with flatMap for two-move sequence" in {
      val board = Board.initial
      val result = for
        b1 <- MoveValidator.applyMove(board, Move(e2, e4))
        b2 <- MoveValidator.applyMove(b1, Move(Square(File.E, Rank.R7), Square(File.E, Rank.R5)))
      yield b2
      result.isSuccess shouldBe true
    }

    "short-circuit chain on first illegal move" in {
      val board  = Board.initial
      val badMove = Move(e2, Square(File.E, Rank.R6))
      val result  = for
        b1 <- MoveValidator.applyMove(board, badMove)
        b2 <- MoveValidator.applyMove(b1, Move(Square(File.E, Rank.R7), Square(File.E, Rank.R5)))
      yield b2
      result.isFailure shouldBe true
    }

    "return MoveSuccess after pawn promotion" in {
      // set up a board with a white pawn on a7
      val pawnOnA7 = Board.initial.copy(
        pieces = Board.initial.pieces
          - Square(File.A, Rank.R2)
          - Square(File.A, Rank.R8)   // clear the black rook so the pawn can promote straight
          + (Square(File.A, Rank.R7) -> Piece(Role.Pawn, Color.White)),
        currentPlayer = Color.White
      )
      val promoMove = Move(Square(File.A, Rank.R7), a8, Some(Role.Queen))
      val result    = MoveValidator.applyMove(pawnOnA7, promoMove)
      result.isSuccess shouldBe true
      result.toOption.flatMap(_.pieceAt(a8)) shouldBe Some(Piece(Role.Queen, Color.White))
    }
  }
