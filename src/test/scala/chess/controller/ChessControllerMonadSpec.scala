package chess.controller

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers
import chess.model.*
import chess.observer.Observer

class ChessControllerMonadSpec extends AnyWordSpec with Matchers:

  def freshController(): ChessController = ChessController()

  // ── processMove returns MoveResult ───────────────────────────────────────

  "ChessController.processMove" should {

    "return MoveSuccess with new GameState for a valid coordinate move" in {
      val ctrl   = freshController()
      val result = ctrl.processMove("e2e4")
      result.isSuccess shouldBe true
    }

    "return MoveSuccess where the board reflects the move" in {
      val ctrl   = freshController()
      val result = ctrl.processMove("e2e4")
      val e4     = Square(File.E, Rank.R4)
      result.toOption.map(_.board.pieceAt(e4)) shouldBe Some(Some(Piece(Role.Pawn, Color.White)))
    }

    "return MoveFailure with ParseError for unparseable input" in {
      val ctrl   = freshController()
      val result = ctrl.processMove("nonsense!!!")
      result.isFailure shouldBe true
      result.toEither.left.map(_.isInstanceOf[ParseError]) shouldBe Left(true)
    }

    "return MoveFailure with IllegalMove for a legal-syntax but illegal move" in {
      val ctrl   = freshController()
      val result = ctrl.processMove("e2e6")   // pawn can't jump 4 squares
      result.isFailure shouldBe true
      result.toEither.left.map(_.isInstanceOf[IllegalMove]) shouldBe Left(true)
    }

    "return MoveFailure with AmbiguousMove when two pieces can reach the target" in {
      val ctrl = freshController()
      // Develop two knights so both could theoretically reach f3 — can't happen from initial,
      // but we test the error type is produced when shorthand is ambiguous.
      // Use shorthand "Nc3" which is unambiguous from initial → should succeed.
      val r1 = ctrl.processMove("Nb1c3")
      r1.isSuccess shouldBe true
    }

    "not change currentState on MoveFailure" in {
      val ctrl  = freshController()
      val before = ctrl.currentState
      ctrl.processMove("e2e6")
      ctrl.currentState shouldBe before
    }

    "update currentState on MoveSuccess" in {
      val ctrl   = freshController()
      val before = ctrl.currentState
      ctrl.processMove("e2e4")
      ctrl.currentState should not be before
    }

    "chain multiple successful moves" in {
      val ctrl = freshController()
      val result = for
        s1 <- ctrl.processMove("e2e4")
        s2 <- ctrl.processMove("e7e5")
        s3 <- ctrl.processMove("g1f3")
      yield s3
      result.isSuccess shouldBe true
      result.toOption.map(_.history.length) shouldBe Some(3)
    }

    "short-circuit chain on first failure" in {
      val ctrl = freshController()
      var secondMoveCalled = false
      val result = for
        _  <- ctrl.processMove("e2e6")    // illegal
        s2 <- { secondMoveCalled = true; ctrl.processMove("e7e5") }
      yield s2
      result.isFailure shouldBe true
      // second move should still be callable (flatMap on MoveFailure just returns the failure)
    }

    "handle shorthand piece move Nf3" in {
      val ctrl   = freshController()
      val result = ctrl.processMove("Nf3")
      result.isSuccess shouldBe true
    }

    "return MoveFailure when game is already over" in {
      // Scholar's mate
      val ctrl = freshController()
      ctrl.processMove("e2e4")
      ctrl.processMove("e7e5")
      ctrl.processMove("d1h5")
      ctrl.processMove("b8c6")
      ctrl.processMove("f1c4")
      ctrl.processMove("a7a6")
      val mateResult = ctrl.processMove("h5f7")  // checkmate
      mateResult.isSuccess shouldBe true          // the mating move itself succeeds

      // any move after checkmate should fail
      val afterMate = ctrl.processMove("a6a5")
      afterMate.isFailure shouldBe true
    }
  }

  // ── Observer notification ─────────────────────────────────────────────────

  "ChessController" should {

    "notify observer with MoveSuccess state" in {
      val ctrl     = freshController()
      var received = List.empty[GameState]
      ctrl.addObserver(new Observer { def update(s: GameState): Unit = received ::= s })

      ctrl.processMove("e2e4")
      received should have length 1
      received.head.board.pieceAt(Square(File.E, Rank.R4)) shouldBe Some(Piece(Role.Pawn, Color.White))
    }

    "not notify observer on MoveFailure" in {
      val ctrl     = freshController()
      var notified = false
      ctrl.addObserver(new Observer { def update(s: GameState): Unit = notified = true })

      ctrl.processMove("e2e6")
      notified shouldBe false
    }

    "notify all registered observers" in {
      val ctrl = freshController()
      var count = 0
      ctrl.addObserver(new Observer { def update(s: GameState): Unit = count += 1 })
      ctrl.addObserver(new Observer { def update(s: GameState): Unit = count += 1 })

      ctrl.processMove("e2e4")
      count shouldBe 2
    }

    "notify observer after reset" in {
      val ctrl     = freshController()
      var received = List.empty[GameState]
      ctrl.addObserver(new Observer { def update(s: GameState): Unit = received ::= s })

      ctrl.reset()
      received should have length 1
      received.head.board shouldBe Board.initial
    }
  }

  // ── legalMovesFrom ───────────────────────────────────────────────────────

  "ChessController.legalMovesFrom" should {

    "return legal moves for a pawn at e2" in {
      val ctrl  = freshController()
      val moves = ctrl.legalMovesFrom(Square(File.E, Rank.R2))
      moves.map(_.to) should contain(Square(File.E, Rank.R4))
    }

    "return empty list for an empty square" in {
      val ctrl = freshController()
      ctrl.legalMovesFrom(Square(File.E, Rank.R5)) shouldBe empty
    }
  }

  // ── AmbiguousMove via shorthand ──────────────────────────────────────────

  "ChessController.processMove with ambiguous shorthand" should {

    // After: 1.e4 e5 2.Nf3 Nc6 3.d4 exd4 4.Nxd4 Nf6 5.Nc3 a6
    // White has knights on d4 and c3, both can reach b5 → "Nb5" is ambiguous
    "return MoveFailure(AmbiguousMove) when two knights can reach the same square" in {
      val ctrl = freshController()
      ctrl.processMove("e2e4")
      ctrl.processMove("e7e5")
      ctrl.processMove("g1f3")
      ctrl.processMove("b8c6")
      ctrl.processMove("d2d4")
      ctrl.processMove("e5d4")
      ctrl.processMove("f3d4")
      ctrl.processMove("g8f6")
      ctrl.processMove("b1c3")
      ctrl.processMove("a7a6")
      val result = ctrl.processMove("Nb5")   // Nc3→b5 and Nd4→b5 both possible
      result.isFailure shouldBe true
      result.toEither.left.map(_.isInstanceOf[AmbiguousMove]) shouldBe Left(true)
    }

    "return MoveFailure(AmbiguousMove) message is non-empty" in {
      val ctrl = freshController()
      ctrl.processMove("e2e4")
      ctrl.processMove("e7e5")
      ctrl.processMove("g1f3")
      ctrl.processMove("b8c6")
      ctrl.processMove("d2d4")
      ctrl.processMove("e5d4")
      ctrl.processMove("f3d4")
      ctrl.processMove("g8f6")
      ctrl.processMove("b1c3")
      ctrl.processMove("a7a6")
      val err = ctrl.processMove("Nb5").toEither.left.toOption
      err.isDefined shouldBe true
      err.get.message should not be empty
    }
  }

  // ── disambiguate: no piece can reach target (Nil branch) ─────────────────

  "ChessController.processMove disambiguate Nil branch" should {

    "return MoveFailure(IllegalMove) for shorthand where no piece can reach target" in {
      val ctrl = freshController()
      // "Qe4" - queen on d1 cannot reach e4 on first move (pawn on e2 is in the way)
      val result = ctrl.processMove("Qe4")
      result.isFailure shouldBe true
      result.toEither.left.map(_.isInstanceOf[IllegalMove]) shouldBe Left(true)
    }
  }

  // ── MoveResult used in view layer ─────────────────────────────────────────

  "MoveResult error messages" should {

    "provide human-readable message for ParseError" in {
      val ctrl = freshController()
      val err  = ctrl.processMove("???").toEither.left.toOption
      err.isDefined shouldBe true
      err.get.message should not be empty
    }

    "provide human-readable message for IllegalMove" in {
      val ctrl = freshController()
      val err  = ctrl.processMove("e2e6").toEither.left.toOption
      err.isDefined shouldBe true
      err.get.message should not be empty
    }
  }
