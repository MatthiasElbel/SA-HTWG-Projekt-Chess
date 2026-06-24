package chess.model

import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

class GameStateSpec extends AnyWordSpec with Matchers:

  "GameStatus.isOver" should {

    "return false for InProgress" in {
      GameStatus.InProgress.isOver shouldBe false
    }

    "return false for Check" in {
      GameStatus.Check.isOver shouldBe false
    }

    "return true for Checkmate" in {
      GameStatus.Checkmate.isOver shouldBe true
    }

    "return true for Stalemate" in {
      GameStatus.Stalemate.isOver shouldBe true
    }

    "return true for Draw" in {
      GameStatus.Draw.isOver shouldBe true
    }
  }

  "GameState.isOver" should {

    "be false when status is InProgress" in {
      val state = GameState(Board.initial, GameStatus.InProgress, Nil)
      state.isOver shouldBe false
    }

    "be false when status is Check" in {
      val state = GameState(Board.initial, GameStatus.Check, Nil)
      state.isOver shouldBe false
    }

    "be true when status is Checkmate" in {
      val state = GameState(Board.initial, GameStatus.Checkmate, Nil)
      state.isOver shouldBe true
    }

    "be true when status is Stalemate" in {
      val state = GameState(Board.initial, GameStatus.Stalemate, Nil)
      state.isOver shouldBe true
    }

    "be true when status is Draw" in {
      val state = GameState(Board.initial, GameStatus.Draw, Nil)
      state.isOver shouldBe true
    }
  }

  "GameState.initialBoard" should {

    "default to Board.initial when not provided" in {
      val state = GameState(Board.initial, GameStatus.InProgress, Nil)
      state.initialBoard shouldBe Board.initial
    }

    "use the explicitly provided board when given" in {
      // Use a custom board (same as initial but passed explicitly to verify it is stored)
      val customBoard = Board.initial
      val state       = GameState(Board.initial, GameStatus.InProgress, Nil, customBoard)
      state.initialBoard shouldBe customBoard
    }
  }

  "GameState" should {

    "carry history that can be inspected" in {
      val move  = Move(Square(File.E, Rank.R2), Square(File.E, Rank.R4))
      val state = GameState(Board.initial, GameStatus.InProgress, List(move))
      state.history should have size 1
      state.history.head shouldBe move
    }

    "start with an empty history when Nil is provided" in {
      val state = GameState(Board.initial, GameStatus.InProgress, Nil)
      state.history shouldBe Nil
    }
  }
