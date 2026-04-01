package chess.view

import chess.controller.ChessController
import chess.model.*
import scala.swing.*
import scala.swing.event.*
import java.awt.{Color as AwtColor, Font, Graphics2D, RenderingHints}
import javax.swing.{SwingUtilities, BorderFactory}

class GuiView(controller: ChessController):
  // var allowed in View state container for UI state — same rationale as Controller
  private var selectedSquare: Option[Square] = None
  private var highlightedSquares: Set[Square] = Set.empty
  private var currentState: GameState = controller.currentState

  // Register as observer — closure captures this.onUpdate // [CLOSURE]
  controller.addObserver(onUpdate)

  // [CLOSURE] - captures selectedSquare, highlightedSquares, currentState
  private def onUpdate(state: GameState): Unit =
    currentState = state
    if state.isOver then
      selectedSquare = None
      highlightedSquares = Set.empty
    SwingUtilities.invokeLater(() => {
      boardPanel.repaint()
      updateStatus(state)
    })

  private val SQ_SIZE = 64
  private val BOARD_SIZE = SQ_SIZE * 8

  // ---- Status bar ----
  private val statusLabel = new Label("White's turn"):
    font = new Font("SansSerif", Font.BOLD, 14)
    border = BorderFactory.createEmptyBorder(6, 10, 6, 10)

  private def updateStatus(state: GameState): Unit =
    statusLabel.text = state.status match
      case GameStatus.InProgress => s"${state.board.currentPlayer}'s turn"
      case GameStatus.Check      => s"${state.board.currentPlayer} is in CHECK!"
      case GameStatus.Checkmate  => s"Checkmate! ${state.board.currentPlayer.opposite} wins!"
      case GameStatus.Stalemate  => "Stalemate — Draw!"
      case GameStatus.Draw       => "Draw by 50-move rule!"

  // ---- Move input field ----
  private val moveInput = new TextField(10):
    font = new Font("Monospaced", Font.PLAIN, 13)

  private val moveButton = new Button("Move"):
    reactions += { case ButtonClicked(_) => submitMove(moveInput.text) }

  private def submitMove(input: String): Unit =
    controller.processMove(input) match
      case Right(_)  => moveInput.text = ""
      case Left(err) =>
        Dialog.showMessage(boardPanel, err, "Invalid move", Dialog.Message.Warning)

  // ---- Board panel ----
  private val boardPanel: Panel = new Panel:
    preferredSize = new Dimension(BOARD_SIZE, BOARD_SIZE)
    background = AwtColor.WHITE
    listenTo(mouse.clicks)

    reactions += {
      case MouseClicked(_, pt, _, _, _) =>
        val fi = pt.x / SQ_SIZE
        val ri = 7 - (pt.y / SQ_SIZE)
        Square.fromIndices(fi, ri).foreach(handleClick) // [MONAD]
        repaint()
    }

    override def paintComponent(g: Graphics2D): Unit =
      super.paintComponent(g)
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
      drawBoard(g)
      drawPieces(g)
      drawCoordinates(g)

  // [CLOSURE] - handleClick captures selectedSquare, highlightedSquares, currentState
  private def handleClick(sq: Square): Unit =
    if currentState.isOver then ()
    else
      selectedSquare match
        case None =>
          currentState.board.pieceAt(sq).filter(_.color == currentState.board.currentPlayer) // [MONAD]
            .foreach { _ =>
              selectedSquare = Some(sq)
              highlightedSquares = controller.legalMovesFrom(sq).map(_.to).toSet
            }
        case Some(from) =>
          if highlightedSquares.contains(sq) then
            // Build move string; auto-promote to queen
            val promSuffix = currentState.board.pieceAt(from)
              .filter(_.role == Role.Pawn)                     // [MONAD]
              .filter(_ => sq.rankIdx == 7 || sq.rankIdx == 0) // [MONAD]
              .map(_ => "Q")
              .getOrElse("")
            controller.processMove(s"$from$sq$promSuffix") match
              case Right(_) => ()
              case Left(_)  => ()
            selectedSquare = None
            highlightedSquares = Set.empty
          else
            // Re-select if clicking own piece
            currentState.board.pieceAt(sq).filter(_.color == currentState.board.currentPlayer) // [MONAD]
              .fold {
                selectedSquare = None
                highlightedSquares = Set.empty
              } { _ =>
                selectedSquare = Some(sq)
                highlightedSquares = controller.legalMovesFrom(sq).map(_.to).toSet
              }

  // ---- Drawing helpers ----
  private val lightSq  = new AwtColor(240, 217, 181)
  private val darkSq   = new AwtColor(181, 136, 99)
  private val selColor = new AwtColor(186, 202, 68, 220)
  private val hlColor  = new AwtColor(106, 176, 76, 160)

  private def drawBoard(g: Graphics2D): Unit =
    for fi <- 0 to 7; ri <- 0 to 7 do
      val x = fi * SQ_SIZE
      val y = (7 - ri) * SQ_SIZE
      Square.fromIndices(fi, ri).foreach { sq => // [MONAD]
        val isLight     = (fi + ri) % 2 == 1
        val isSelected  = selectedSquare.contains(sq)
        val isHighlight = highlightedSquares.contains(sq)
        val color =
          if isSelected       then selColor
          else if isHighlight then hlColor
          else if isLight     then lightSq
          else                     darkSq
        g.setColor(color)
        g.fillRect(x, y, SQ_SIZE, SQ_SIZE)
      }

  private def drawPieces(g: Graphics2D): Unit =
    val pieceFont = new Font("Serif", Font.PLAIN, (SQ_SIZE * 0.75).toInt)
    g.setFont(pieceFont)
    val fm = g.getFontMetrics(pieceFont)
    for fi <- 0 to 7; ri <- 0 to 7 do
      val x = fi * SQ_SIZE
      val y = (7 - ri) * SQ_SIZE
      Square.fromIndices(fi, ri)
        .flatMap(currentState.board.pieceAt) // [MONAD]
        .foreach { piece =>
          val sym = piece.symbol
          val tx  = x + (SQ_SIZE - fm.stringWidth(sym)) / 2
          val ty  = y + (SQ_SIZE + fm.getAscent - fm.getDescent) / 2
          // Draw shadow for contrast
          val shadowColor = if piece.color == Color.White then AwtColor.DARK_GRAY else AwtColor.LIGHT_GRAY
          g.setColor(shadowColor)
          g.drawString(sym, tx + 1, ty + 1)
          g.setColor(if piece.color == Color.White then AwtColor.WHITE else new AwtColor(20, 20, 20))
          g.drawString(sym, tx, ty)
        }

  private def drawCoordinates(g: Graphics2D): Unit =
    val coordFont = new Font("SansSerif", Font.BOLD, 10)
    g.setFont(coordFont)
    for i <- 0 to 7 do
      g.setColor(if i % 2 == 0 then lightSq else darkSq)
      g.drawString(('a' + i).toChar.toString, i * SQ_SIZE + SQ_SIZE - 10, BOARD_SIZE - 2)
      g.drawString((i + 1).toString, 2, (7 - i) * SQ_SIZE + 12)

  // ---- Frame assembly ----
  val frame: Frame = new MainFrame:
    title = "Chess"
    resizable = false

    val inputRow = new FlowPanel(FlowPanel.Alignment.Left)(
      new Label("Move:"), moveInput, moveButton,
      Button("Reset") { controller.reset() }
    )

    contents = new BorderPanel:
      layout(boardPanel)  = BorderPanel.Position.Center
      layout(statusLabel) = BorderPanel.Position.North
      layout(inputRow)    = BorderPanel.Position.South

    centerOnScreen()

  def show(): Unit =
    frame.visible = true
