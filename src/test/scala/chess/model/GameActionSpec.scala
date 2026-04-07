package chess.model

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

class GameActionSpec extends AnyWordSpec with Matchers:

  val e2 = Square(File.E, Rank.R2)
  val e4 = Square(File.E, Rank.R4)
  val e7 = Square(File.E, Rank.R7)
  val e5 = Square(File.E, Rank.R5)

  // ── GameAction.pure ───────────────────────────────────────────────────────

  "GameAction.pure" should {

    "return the value unchanged without modifying the board" in {
      val action        = GameAction.pure(42)
      val (board, value) = action.run(Board.initial)
      value shouldBe 42
      board shouldBe Board.initial
    }

    "work with any type" in {
      val (_, s) = GameAction.pure("hello").run(Board.initial)
      s shouldBe "hello"
    }
  }

  // ── GameAction.get ────────────────────────────────────────────────────────

  "GameAction.get" should {

    "return the current board as the value" in {
      val (board, value) = GameAction.get.run(Board.initial)
      value shouldBe Board.initial
      board shouldBe Board.initial
    }
  }

  // ── GameAction.set ────────────────────────────────────────────────────────

  "GameAction.set" should {

    "replace the board state" in {
      val customBoard = Board.initial.copy(currentPlayer = Color.Black)
      val (board, _)  = GameAction.set(customBoard).run(Board.initial)
      board shouldBe customBoard
    }

    "return Unit" in {
      val (_, value) = GameAction.set(Board.initial).run(Board.initial)
      value shouldBe ()
    }
  }

  // ── GameAction.modify ─────────────────────────────────────────────────────

  "GameAction.modify" should {

    "apply a function to the board" in {
      val flip           = (b: Board) => b.copy(currentPlayer = b.currentPlayer.opposite)
      val (board, _)     = GameAction.modify(flip).run(Board.initial)
      board.currentPlayer shouldBe Color.Black
    }

    "return Unit" in {
      val (_, value) = GameAction.modify(identity).run(Board.initial)
      value shouldBe ()
    }
  }

  // ── map ───────────────────────────────────────────────────────────────────

  "GameAction.map" should {

    "transform the result value without changing board" in {
      val action         = GameAction.pure(3).map(_ * 10)
      val (board, value) = action.run(Board.initial)
      value shouldBe 30
      board shouldBe Board.initial
    }

    "obey functor identity law" in {
      val a             = GameAction.pure(5)
      val (b1, v1)      = a.run(Board.initial)
      val (b2, v2)      = a.map(identity).run(Board.initial)
      v1 shouldBe v2
      b1 shouldBe b2
    }

    "obey functor composition law" in {
      val f             = (n: Int) => n + 1
      val g             = (n: Int) => n * 2
      val a             = GameAction.pure(4)
      val (_, v1)       = a.map(f andThen g).run(Board.initial)
      val (_, v2)       = a.map(f).map(g).run(Board.initial)
      v1 shouldBe v2
    }
  }

  // ── flatMap ───────────────────────────────────────────────────────────────

  "GameAction.flatMap" should {

    "sequence two board-modifying actions" in {
      val move1 = Move(e2, e4)
      val move2 = Move(e7, e5)

      val action = for
        _ <- GameAction.modify(b => MoveValidator.applyMove(b, move1).toOption.getOrElse(b))
        _ <- GameAction.modify(b => MoveValidator.applyMove(b, move2).toOption.getOrElse(b))
        b <- GameAction.get
      yield b

      val (finalBoard, _) = action.run(Board.initial)
      finalBoard.pieceAt(e4) shouldBe Some(Piece(Role.Pawn, Color.White))
      finalBoard.pieceAt(e5) shouldBe Some(Piece(Role.Pawn, Color.Black))
    }

    "obey monad left identity: pure(a).flatMap(f) == f(a)" in {
      val f             = (n: Int) => GameAction.pure(n * 2)
      val (_, v1)       = GameAction.pure(3).flatMap(f).run(Board.initial)
      val (_, v2)       = f(3).run(Board.initial)
      v1 shouldBe v2
    }

    "obey monad right identity: m.flatMap(pure) == m" in {
      val m             = GameAction.pure(7)
      val (_, v1)       = m.run(Board.initial)
      val (_, v2)       = m.flatMap(GameAction.pure).run(Board.initial)
      v1 shouldBe v2
    }

    "obey monad associativity law" in {
      val f = (n: Int) => GameAction.pure(n + 1)
      val g = (n: Int) => GameAction.pure(n * 2)
      val m = GameAction.pure(3)
      val (_, v1) = m.flatMap(f).flatMap(g).run(Board.initial)
      val (_, v2) = m.flatMap(n => f(n).flatMap(g)).run(Board.initial)
      v1 shouldBe v2
    }

    "support for-comprehension syntax" in {
      val action = for
        a <- GameAction.pure(10)
        b <- GameAction.pure(20)
      yield a + b
      val (_, value) = action.run(Board.initial)
      value shouldBe 30
    }
  }

  // ── applyMoveAction ───────────────────────────────────────────────────────

  "GameAction.applyMove" should {

    "advance the board state for a legal move" in {
      val action         = GameAction.applyMove(Move(e2, e4))
      val (board, result) = action.run(Board.initial)
      result.isSuccess shouldBe true
      board.pieceAt(e4) shouldBe Some(Piece(Role.Pawn, Color.White))
    }

    "leave the board unchanged for an illegal move" in {
      val badMove        = Move(e2, Square(File.E, Rank.R6))
      val action         = GameAction.applyMove(badMove)
      val (board, result) = action.run(Board.initial)
      result.isFailure shouldBe true
      board shouldBe Board.initial
    }

    "chain two legal moves via for-comprehension" in {
      val action = for
        r1 <- GameAction.applyMove(Move(e2, e4))
        r2 <- GameAction.applyMove(Move(e7, e5))
        b  <- GameAction.get
      yield b

      val (finalBoard, _) = action.run(Board.initial)
      finalBoard.pieceAt(e4) shouldBe Some(Piece(Role.Pawn, Color.White))
      finalBoard.pieceAt(e5) shouldBe Some(Piece(Role.Pawn, Color.Black))
      finalBoard.currentPlayer shouldBe Color.White
    }
  }
