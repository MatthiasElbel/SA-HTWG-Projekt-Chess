package chess

import chess.controller.ChessController
import chess.model.MoveValidator
import chess.view.{TuiView, GuiView}

@main def main(args: String*): Unit =
  val mode = args.headOption.getOrElse("tui").toLowerCase
  val controller = new ChessController()

  mode match
    case "gui" =>
      // Must start Swing on EDT
      javax.swing.SwingUtilities.invokeLater { () =>
        val gui = new GuiView(controller)
        gui.show()
      }
    case _ =>
      val tui = new TuiView(controller)
      tui.start()
