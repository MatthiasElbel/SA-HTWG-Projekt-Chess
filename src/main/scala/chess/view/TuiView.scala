package chess.view

import chess.controller.Controller
import chess.model.*
import chess.observer.Observer
import scala.io.StdIn

class TuiView(controller: Controller) extends Observer:
  controller.addObserver(this)

  def update(state: GameState): Unit = render(state)

  private def render(state: GameState): Unit =
    println("\n" + boardString(state.board))
    println(statusLine(state))

  private def boardString(board: Board): String =
    val border = "  +---+---+---+---+---+---+---+---+"
    val rows = (7 to 0 by -1).map { ri =>
      val rankLabel = s"${ri + 1} |"
      val cells = (0 to 7).map { fi =>
        Square.fromIndices(fi, ri)
          .flatMap(board.pieceAt)     // [MONAD]
          .map(_.symbol)
          .getOrElse(" ")             // [MONAD]
      }.mkString(" | ")
      s"$rankLabel $cells |"
    }
    val files = "    a   b   c   d   e   f   g   h"
    (border +: rows.flatMap(r => List(r, border)) :+ files).mkString("\n")

  private def statusLine(state: GameState): String =
    state.status match
      case GameStatus.Checkmate  => s"Checkmate! ${state.board.currentPlayer.opposite} wins!"
      case GameStatus.Stalemate  => "Draw by stalemate."
      case GameStatus.Draw       => "Draw by 50-move rule."
      case GameStatus.Check      => s"${state.board.currentPlayer} is in check! Enter move:"
      case GameStatus.InProgress => s"${state.board.currentPlayer}'s turn. Enter move (e.g. e2e4, Nf3):"

  def start(): Unit =
    println("=== Chess ===  (type 'quit' to exit, 'reset' to restart)")
    render(controller.currentState)
    gameLoop()

  private def gameLoop(): Unit =
    var running = true
    while running && !controller.currentState.isOver do
      Option(StdIn.readLine()) match
        case None => running = false
        case Some(rawInput) =>
          rawInput.trim match
            case "quit"  => running = false
            case "reset" => controller.reset()
            case ""      => ()
            case cmd     =>
              controller.processMove(cmd) match
                case MoveFailure(err) => println(s"  ✗ ${err.message}")
                case MoveSuccess(_)   => ()
    if controller.currentState.isOver then
      println("Game over. Press Enter to exit.")
      StdIn.readLine()
