package chess.controller

import chess.model.*
import chess.observer.Observer
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

class ChessControllerLoadStateSpec extends AnyWordSpec with Matchers:

  private def freshState: GameState =
    GameState(Board.initial, GameStatus.InProgress, Nil, Board.initial)

  private def stateAfterE4: GameState =
    val ctrl = new ChessController()
    ctrl.processMove("e2e4")
    ctrl.currentState

  "ChessController.loadState" should {

    "replace currentState with the given GameState" in {
      val ctrl   = new ChessController()
      ctrl.processMove("e2e4")                    // move away from initial
      val target = freshState
      ctrl.loadState(target)
      ctrl.currentState shouldBe target
    }

    "allow loading a non-initial GameState" in {
      val ctrl = new ChessController()
      val movedState = stateAfterE4
      ctrl.loadState(movedState)
      ctrl.currentState shouldBe movedState
    }

    "notify a single observer with the loaded state" in {
      val ctrl = new ChessController()
      var received: Option[GameState] = None
      ctrl.addObserver(state => received = Some(state))
      val target = freshState
      ctrl.loadState(target)
      received shouldBe Some(target)
    }

    "notify all registered observers" in {
      val ctrl = new ChessController()
      var calls = 0
      ctrl.addObserver(_ => calls += 1)
      ctrl.addObserver(_ => calls += 1)
      ctrl.addObserver(_ => calls += 1)
      ctrl.loadState(freshState)
      calls shouldBe 3
    }

    "notify observer with the exact state that was loaded" in {
      val ctrl   = new ChessController()
      var received: Option[GameState] = None
      ctrl.addObserver(s => received = Some(s))
      val target = stateAfterE4
      ctrl.loadState(target)
      received shouldBe Some(target)
    }

    "leave currentState accessible and correct after loading" in {
      val ctrl = new ChessController()
      ctrl.loadState(freshState)
      ctrl.currentState.board shouldBe Board.initial
      ctrl.currentState.status shouldBe GameStatus.InProgress
      ctrl.currentState.history shouldBe Nil
    }

    "allow subsequent moves after loading a state" in {
      val ctrl = new ChessController()
      ctrl.loadState(freshState)
      val result = ctrl.processMove("e2e4")
      result shouldBe a[MoveSuccess[_]]
      ctrl.currentState.history.length shouldBe 1
    }

    "preserve the initialBoard of the loaded state" in {
      val ctrl = new ChessController()
      ctrl.loadState(freshState)
      ctrl.currentState.initialBoard shouldBe Board.initial
    }
  }
