package chess.parser.pgn

import chess.model.*
import chess.parser.fen.RegexFenParser
import java.time.LocalDate
import java.time.format.DateTimeFormatter

// Converts a GameState to a PGN string (Portable Game Notation).
// Move history in GameState is newest-first; we reverse it before serialisation.
object PgnSerializer:

  def serialize(state: GameState): String =
    val result   = resultToken(state)
    val headers  = buildHeaders(result, state.initialBoard)
    val moveText = buildMoveText(state, result)
    s"$headers\n\n$moveText"

  // ── Result token ────────────────────────────────────────────────────────────

  private def resultToken(state: GameState): String = state.status match
    case GameStatus.Checkmate =>
      // currentPlayer is the side that is mated (they are to move, but can't)
      if state.board.currentPlayer == Color.White then "0-1" else "1-0"
    case GameStatus.Stalemate | GameStatus.Draw => "1/2-1/2"
    case _                                       => "*"

  // ── PGN headers ─────────────────────────────────────────────────────────────

  private def buildHeaders(result: String, initialBoard: Board): String =
    val date = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy.MM.dd"))
    val standard = List(
      s"""[Event "Chess Game"]""",
      s"""[Site "localhost"]""",
      s"""[Date "$date"]""",
      s"""[White "White"]""",
      s"""[Black "Black"]""",
      s"""[Result "$result"]"""
    )
    // Include FEN + SetUp headers when the game does not start from the standard initial position
    val fenHeaders: List[String] =
      if initialBoard != Board.initial then
        val fen = new RegexFenParser().serialize(initialBoard)
        List(s"""[FEN "$fen"]""", """[SetUp "1"]""")
      else Nil
    (standard ++ fenHeaders).mkString("\n")

  // ── Public SAN history ──────────────────────────────────────────────────────

  /** Returns move history as SAN strings in oldest-first order (no annotations).
   *  Used by GameCodecs to build the JSON history field. */
  def sanList(state: GameState): List[String] =
    val moves = state.history.reverse
    if moves.isEmpty then Nil
    else
      val boardsBefore: List[Board] =
        moves.scanLeft(state.initialBoard) { (board, move) =>
          MoveValidator.applyMove(board, move).toOption.getOrElse(board)
        }.init
      boardsBefore.zip(moves).map { case (boardBefore, move) => toSan(boardBefore, move) }

  // ── Move text ────────────────────────────────────────────────────────────────

  private def buildMoveText(state: GameState, result: String): String =
    val moves = state.history.reverse
    if moves.isEmpty then result
    else
      // Replay from the game's actual starting position to get board-before each move
      val boardsBefore: List[Board] =
        moves.scanLeft(state.initialBoard) { (board, move) =>
          MoveValidator.applyMove(board, move).toOption.getOrElse(board)
        }.init   // scanLeft produces n+1 elements; init drops the last board

      val sanList: List[String] =
        boardsBefore.zip(moves).map { case (boardBefore, move) =>
          val boardAfter = MoveValidator.applyMove(boardBefore, move).toOption.getOrElse(boardBefore)
          val annotation = MoveValidator.gameStatus(boardAfter) match
            case GameStatus.Checkmate => "#"
            case GameStatus.Check     => "+"
            case _                    => ""
          toSan(boardBefore, move) + annotation
        }

      // Group pairs into numbered move strings: "1. e4 e5", "2. Nf3 Nc6", …
      val numbered = sanList
        .grouped(2)
        .zipWithIndex
        .map { case (pair, idx) => pair.mkString(s"${idx + 1}. ", " ", "") }
        .mkString(" ")

      s"$numbered $result"

  // ── SAN conversion ───────────────────────────────────────────────────────────

  // [CURRYING] boardBefore is fixed; move varies when called from buildMoveText
  private def toSan(boardBefore: Board, move: Move): String =
    val piece = boardBefore.pieces(move.from)

    // Castling: king moves exactly 2 files
    if piece.role == Role.King && math.abs(move.to.fileIdx - move.from.fileIdx) == 2 then
      if move.to.fileIdx > move.from.fileIdx then "O-O" else "O-O-O"

    // Pawn move
    else if piece.role == Role.Pawn then
      val isCapture  = move.from.fileIdx != move.to.fileIdx
      val fromFile   = move.from.file.toString.toLowerCase
      val promoSuffix = move.promotion.map(r => s"=${roleChar(r)}").getOrElse("") // [MONAD]
      if isCapture then s"${fromFile}x${move.to}$promoSuffix"
      else              s"${move.to}$promoSuffix"

    // Piece move
    else
      val roleStr    = roleChar(piece.role).toString
      val isCapture  = boardBefore.isOccupied(move.to)
      val captureStr = if isCapture then "x" else ""
      val disambig   = disambiguation(boardBefore, move, piece.role)
      s"$roleStr$disambig$captureStr${move.to}"

  private def roleChar(role: Role): Char = role match
    case Role.King   => 'K'
    case Role.Queen  => 'Q'
    case Role.Rook   => 'R'
    case Role.Bishop => 'B'
    case Role.Knight => 'N'
    case Role.Pawn   => 'P'

  // Returns the disambiguating prefix ("", "a", "1", or "a1") for piece moves.
  private def disambiguation(board: Board, move: Move, role: Role): String =
    // All other legal moves by the same role and color that reach the same target
    val rivals = MoveValidator.legalMoves(board).filter { m =>
      m.from != move.from &&
      m.to   == move.to   &&
      board.pieces.get(m.from).exists(p => p.role == role && p.color == board.currentPlayer)
    }
    if rivals.isEmpty then ""
    else
      val differentFile = rivals.forall(_.from.fileIdx != move.from.fileIdx)
      val differentRank = rivals.forall(_.from.rankIdx != move.from.rankIdx)
      if differentFile      then move.from.file.toString.toLowerCase // file disambiguates
      else if differentRank then (move.from.rankIdx + 1).toString    // rank disambiguates
      else                       move.from.toString                  // need both
