package chess.view

import chess.controller.Controller
import chess.model.*
import chess.observer.Observer
import chess.parser.{BoardNotationParser, BoardParserFactory, NotationFormat, ParserType}
import scala.swing.*
import scala.swing.event.*
import java.awt.{Color as AwtColor, Font, Graphics2D, RenderingHints, BasicStroke, GradientPaint}
import java.awt.geom.RoundRectangle2D
import javax.swing.{SwingUtilities, BorderFactory, UIManager}

class GuiView(controller: Controller) extends Observer:
  private var selectedSquare: Option[Square]   = None
  private var highlightedSquares: Set[Square]  = Set.empty
  private var hoveredSquare: Option[Square]    = None
  private var currentState: GameState          = controller.currentState

  // Parser instances for FEN input / PENG display
  private val fenParser:  BoardNotationParser = BoardParserFactory.create(NotationFormat.FEN)(ParserType.Combinator)
  private val pengParser: BoardNotationParser = BoardParserFactory.create(NotationFormat.PENG)(ParserType.Combinator)

  controller.addObserver(this)

  def update(state: GameState): Unit =
    currentState = state
    if state.isOver then
      selectedSquare    = None
      highlightedSquares = Set.empty
    SwingUtilities.invokeLater(() => {
      boardPanel.repaint()
      updateStatus(state)
      updatePengDisplay(state.board)
    })

  // ── Dimensions ──────────────────────────────────────────────────────────
  private val SQ      = 80
  private val BOARD   = SQ * 8
  private val COORD_W = 22

  // ── Colours ─────────────────────────────────────────────────────────────
  private val clrLight   = new AwtColor(240, 217, 181)
  private val clrDark    = new AwtColor(181, 136,  99)
  private val clrSel     = new AwtColor(246, 246, 105, 200)
  private val clrMove    = new AwtColor( 80, 170,  80, 170)
  private val clrCapture = new AwtColor(210,  70,  70, 170)
  private val clrHover   = new AwtColor(255, 255, 255,  45)
  private val clrBg      = new AwtColor( 35,  35,  40)
  private val clrPanel   = new AwtColor( 45,  45,  52)
  private val clrText    = new AwtColor(230, 230, 230)
  private val clrAccent  = new AwtColor(105, 179, 105)

  // ── Status bar ───────────────────────────────────────────────────────────
  private val statusLabel = new Label(" "):
    foreground = clrText
    font       = new Font("SansSerif", Font.BOLD, 15)
    horizontalAlignment = Alignment.Center

  private def updateStatus(state: GameState): Unit =
    val txt = state.status match
      case GameStatus.InProgress => s"${state.board.currentPlayer}'s turn"
      case GameStatus.Check      => s"${state.board.currentPlayer} is in CHECK!"
      case GameStatus.Checkmate  => s"Checkmate! ${state.board.currentPlayer.opposite} wins!"
      case GameStatus.Stalemate  => "Stalemate — Draw"
      case GameStatus.Draw       => "Draw by 50-move rule"
    statusLabel.text = txt
    statusLabel.foreground = state.status match
      case GameStatus.Check     => new AwtColor(255, 120, 80)
      case GameStatus.Checkmate => new AwtColor(255,  80, 80)
      case _                    => clrText

  // ── Move input ───────────────────────────────────────────────────────────
  private val moveInput = new TextField(8):
    font       = new Font("Monospaced", Font.PLAIN, 14)
    background = new AwtColor(60, 60, 68)
    foreground = clrText
    border     = BorderFactory.createCompoundBorder(
      BorderFactory.createLineBorder(new AwtColor(80, 80, 90)),
      BorderFactory.createEmptyBorder(4, 8, 4, 8)
    )

  private def styledButton(label: String)(fn: => Unit): Button =
    new Button(label):
      background = clrAccent
      foreground = AwtColor.WHITE
      font       = new Font("SansSerif", Font.BOLD, 13)
      focusPainted = false
      border     = BorderFactory.createCompoundBorder(
        BorderFactory.createLineBorder(clrAccent.darker()),
        BorderFactory.createEmptyBorder(5, 14, 5, 14)
      )
      reactions += { case ButtonClicked(_) => fn }

  private val moveButton  = styledButton("Move")  { submitMove(moveInput.text) }
  private val resetButton = styledButton("Reset") { controller.reset() }

  private def submitMove(input: String): Unit =
    controller.processMove(input) match
      case MoveSuccess(_)   => moveInput.text = ""
      case MoveFailure(err) =>
        Dialog.showMessage(boardPanel, err.message, "Invalid move", Dialog.Message.Warning)

  // ── Board panel ──────────────────────────────────────────────────────────
  private val boardPanel: Panel = new Panel:
    preferredSize = new Dimension(BOARD + COORD_W, BOARD + COORD_W)
    background    = clrBg
    opaque        = true
    listenTo(mouse.clicks, mouse.moves)

    reactions += {
      case MouseClicked(_, pt, _, _, _) =>
        squareAt(pt).foreach(handleClick)
        repaint()

      case MouseMoved(_, pt, _) =>
        val sq = squareAt(pt)
        if sq != hoveredSquare then
          hoveredSquare = sq
          repaint()
    }

    override def paintComponent(g: Graphics2D): Unit =
      super.paintComponent(g)
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,        RenderingHints.VALUE_ANTIALIAS_ON)
      g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,   RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB)
      g.setRenderingHint(RenderingHints.KEY_RENDERING,           RenderingHints.VALUE_RENDER_QUALITY)
      drawBoard(g)
      drawPieces(g)
      drawCoordinates(g)

  private def squareAt(pt: java.awt.Point): Option[Square] =
    val fi = (pt.x - COORD_W) / SQ
    val ri = 7 - (pt.y / SQ)
    if fi >= 0 && fi < 8 && ri >= 0 && ri < 8 then Square.fromIndices(fi, ri)
    else None

  private def handleClick(sq: Square): Unit =
    if currentState.isOver then ()
    else selectedSquare match
      case None =>
        currentState.board.pieceAt(sq)
          .filter(_.color == currentState.board.currentPlayer)
          .foreach { _ =>
            selectedSquare     = Some(sq)
            highlightedSquares = controller.legalMovesFrom(sq).map(_.to).toSet
          }
      case Some(from) =>
        if highlightedSquares.contains(sq) then
          val promSuffix = currentState.board.pieceAt(from)
            .filter(_.role == Role.Pawn)
            .filter(_ => sq.rankIdx == 7 || sq.rankIdx == 0)
            .map(_ => "Q").getOrElse("")
          controller.processMove(s"$from$sq$promSuffix")
          selectedSquare     = None
          highlightedSquares = Set.empty
        else
          currentState.board.pieceAt(sq)
            .filter(_.color == currentState.board.currentPlayer)
            .fold {
              selectedSquare     = None
              highlightedSquares = Set.empty
            } { _ =>
              selectedSquare     = Some(sq)
              highlightedSquares = controller.legalMovesFrom(sq).map(_.to).toSet
            }

  // ── Drawing ──────────────────────────────────────────────────────────────
  private def drawBoard(g: Graphics2D): Unit =
    for fi <- 0 to 7; ri <- 0 to 7 do
      val x = COORD_W + fi * SQ
      val y = (7 - ri) * SQ
      Square.fromIndices(fi, ri).foreach { sq =>
        val isLight = (fi + ri) % 2 == 1

        // base colour
        g.setColor(if isLight then clrLight else clrDark)
        g.fillRect(x, y, SQ, SQ)

        // selected
        if selectedSquare.contains(sq) then
          g.setColor(clrSel)
          g.fillRect(x, y, SQ, SQ)

        // legal move dot / capture ring
        else if highlightedSquares.contains(sq) then
          val hasEnemy = currentState.board.pieceAt(sq)
            .exists(_.color != currentState.board.currentPlayer)
          if hasEnemy then
            g.setColor(clrCapture)
            val stroke = g.getStroke
            g.setStroke(new BasicStroke(4f))
            g.drawOval(x + 4, y + 4, SQ - 8, SQ - 8)
            g.setStroke(stroke)
          else
            g.setColor(clrMove)
            val r = SQ / 5
            g.fillOval(x + SQ / 2 - r, y + SQ / 2 - r, r * 2, r * 2)

        // hover
        if hoveredSquare.contains(sq) then
          g.setColor(clrHover)
          g.fillRect(x, y, SQ, SQ)
      }

  private val pieceFont = new Font("Serif", Font.PLAIN, (SQ * 0.72).toInt)

  private def drawPieces(g: Graphics2D): Unit =
    g.setFont(pieceFont)
    val fm = g.getFontMetrics(pieceFont)
    for fi <- 0 to 7; ri <- 0 to 7 do
      val x = COORD_W + fi * SQ
      val y = (7 - ri) * SQ
      Square.fromIndices(fi, ri)
        .flatMap(currentState.board.pieceAt)
        .foreach { piece =>
          val sym = piece.symbol
          val tx  = x + (SQ - fm.stringWidth(sym)) / 2
          val ty  = y + (SQ + fm.getAscent - fm.getDescent) / 2 - 2

          // drop shadow
          g.setColor(new AwtColor(0, 0, 0, 80))
          g.drawString(sym, tx + 2, ty + 2)

          // piece
          g.setColor(if piece.color == Color.White then AwtColor.WHITE else new AwtColor(25, 25, 25))
          g.drawString(sym, tx, ty)
        }

  private val coordFont = new Font("SansSerif", Font.BOLD, 11)

  private def drawCoordinates(g: Graphics2D): Unit =
    g.setFont(coordFont)
    val fm = g.getFontMetrics(coordFont)
    for i <- 0 to 7 do
      // rank numbers (left)
      val rankStr = (i + 1).toString
      g.setColor(clrText)
      g.drawString(rankStr, (COORD_W - fm.stringWidth(rankStr)) / 2, (7 - i) * SQ + SQ / 2 + fm.getAscent / 2)
      // file letters (bottom)
      val fileStr = ('a' + i).toChar.toString
      g.drawString(fileStr, COORD_W + i * SQ + (SQ - fm.stringWidth(fileStr)) / 2, BOARD + COORD_W - 4)

  // ── FEN input (top-right) ────────────────────────────────────────────────
  private val fenInput = new TextField(30):
    font       = new Font("Monospaced", Font.PLAIN, 12)
    background = new AwtColor(60, 60, 68)
    foreground = clrText
    border     = BorderFactory.createCompoundBorder(
      BorderFactory.createLineBorder(new AwtColor(80, 80, 90)),
      BorderFactory.createEmptyBorder(3, 6, 3, 6)
    )

  private val fenLabel = new Label("FEN:"):
    foreground = clrText
    font       = new Font("SansSerif", Font.PLAIN, 12)

  private val fenButton = styledButton("Load FEN"):
    fenParser.parse(fenInput.text.trim) match
      case Right(board) =>
        controller.loadBoard(board)
        fenInput.text = ""
      case Left(err) =>
        Dialog.showMessage(boardPanel, s"Invalid FEN:\n$err", "FEN Error", Dialog.Message.Error)

  private val fenRow = new FlowPanel(FlowPanel.Alignment.Right)(fenLabel, fenInput, fenButton):
    background = clrPanel
    border     = BorderFactory.createEmptyBorder(4, 8, 4, 8)

  // ── PENG display (pretty-printed, below board) ───────────────────────────
  private val pengDisplay = new TextArea(3, 60):
    font       = new Font("Monospaced", Font.PLAIN, 11)
    background = new AwtColor(28, 28, 32)
    foreground = new AwtColor(160, 220, 160)
    border     = BorderFactory.createCompoundBorder(
      BorderFactory.createLineBorder(new AwtColor(60, 60, 70)),
      BorderFactory.createEmptyBorder(4, 8, 4, 8)
    )
    editable   = false
    lineWrap   = true
    wordWrap   = true

  private def updatePengDisplay(board: Board): Unit =
    // pretty-print: split on ' | ' so each section on its own line
    val raw     = pengParser.serialize(board)
    val pretty  = raw.replace(" | ", "\n")
    pengDisplay.text = pretty

  // ── Frame assembly ───────────────────────────────────────────────────────
  private val inputRow = new FlowPanel(FlowPanel.Alignment.Center)(
    new Label("Move:") { foreground = clrText; font = new Font("SansSerif", Font.PLAIN, 13) },
    moveInput,
    moveButton,
    resetButton
  ):
    background = clrPanel
    border     = BorderFactory.createEmptyBorder(8, 10, 8, 10)

  private val pengRow = new BorderPanel:
    background = new AwtColor(28, 28, 32)
    border     = BorderFactory.createCompoundBorder(
      BorderFactory.createMatteBorder(1, 0, 0, 0, new AwtColor(60, 60, 70)),
      BorderFactory.createEmptyBorder(4, 8, 4, 8)
    )
    layout(new Label("PENG:") {
      foreground = new AwtColor(120, 180, 120)
      font       = new Font("SansSerif", Font.BOLD, 11)
    }) = BorderPanel.Position.West
    layout(new ScrollPane(pengDisplay):
      background = new AwtColor(28, 28, 32)
      border     = BorderFactory.createEmptyBorder()
    ) = BorderPanel.Position.Center

  private val southPanel = new BoxPanel(Orientation.Vertical):
    background = clrPanel
    contents += inputRow
    contents += pengRow

  private val statusBar = new BorderPanel:
    background = clrBg
    border     = BorderFactory.createEmptyBorder(6, 10, 4, 10)
    layout(statusLabel) = BorderPanel.Position.Center

  private val northPanel = new BorderPanel:
    background = clrPanel
    layout(statusBar) = BorderPanel.Position.Center
    layout(fenRow)    = BorderPanel.Position.East

  val frame: Frame = new MainFrame:
    title     = "Chess"
    resizable = false
    background = clrBg

    contents = new BorderPanel:
      background = clrBg
      layout(northPanel) = BorderPanel.Position.North
      layout(boardPanel) = BorderPanel.Position.Center
      layout(southPanel) = BorderPanel.Position.South

    centerOnScreen()

  updateStatus(currentState)
  updatePengDisplay(currentState.board)

  def show(): Unit = frame.visible = true
