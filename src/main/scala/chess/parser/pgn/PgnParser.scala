package chess.parser.pgn

import chess.model.*
import chess.parser.fen.RegexFenParser
import scala.util.parsing.combinator.RegexParsers

// PGN Deserializer — parses a PGN string back to a GameState by replaying SAN moves.
// Implemented with scala-parser-combinators RegexParsers (no split()).
object PgnParser extends RegexParsers:

  override def skipWhitespace = true

  def parse(pgn: String): Either[String, GameState] = // [MONAD]
    if pgn.trim.isEmpty then Left("Empty PGN string")
    else
      parseAll(pgnFile, pgn.trim) match
        case Success(result, _) => result
        case Failure(msg, _)    => Left(s"Parse failure: $msg")
        case Error(msg, _)      => Left(s"Parse error: $msg")

  // ── Top-level grammar ──────────────────────────────────────────────────────

  private def pgnFile: Parser[Either[String, GameState]] =
    headers ~ moveText ^^ { case hdrs ~ sanMoves =>
      replaySanMoves(hdrs.startingBoard, sanMoves, hdrs.startingBoard) // [MONAD]
    }

  // ── Headers ────────────────────────────────────────────────────────────────

  private case class Headers(startingBoard: Board)

  private def headers: Parser[Headers] =
    rep(header) ^^ { tags =>
      val fenOpt = tags.collectFirst { case ("FEN", fen) => fen } // [MONAD]
      val startBoard = fenOpt
        .flatMap(fen => new RegexFenParser().parse(fen).toOption)  // [MONAD]
        .getOrElse(Board.initial)
      Headers(startBoard)
    }

  private def header: Parser[(String, String)] =
    "[" ~> (tagName ~ tagValue) <~ "]" ^^ { case name ~ value => (name, value) }

  private def tagName: Parser[String] = """[A-Za-z][A-Za-z0-9_]*""".r

  // tagValue matches a quoted string and strips the surrounding quotes
  private def tagValue: Parser[String] =
    """"[^"]*"""".r ^^ { s => s.drop(1).dropRight(1) }

  // ── Move text ──────────────────────────────────────────────────────────────

  private def moveText: Parser[List[String]] =
    rep(movePair) ~ resultToken ^^ { case pairs ~ _ => pairs.flatten }

  private def movePair: Parser[List[String]] =
    moveNumber ~ sanMove ~ opt(sanMove) ^^ { case _ ~ white ~ black =>
      List(white) ++ black.toList
    }

  private def moveNumber: Parser[String] = """\d+\.""".r

  private def resultToken: Parser[String] = "1-0" | "0-1" | "1/2-1/2" | "*"

  // ── SAN tokens ────────────────────────────────────────────────────────────

  // Strips check (+), checkmate (#), and annotation (!, ?) suffixes
  private def annotations: Parser[String] = """[+#!?]{1,2}""".r

  private def sanMove: Parser[String] =
    sanToken <~ opt(annotations)

  // Ordered from most-specific to least-specific to avoid incorrect prefix matches.
  // Java's regex engine backtracks on optional groups, so [KQRBN][a-h]?[1-8]?x?[a-h][1-8]
  // correctly handles "Nf3" (no disambig), "Nbd4" (file disambig), "R1e2" (rank disambig).
  private def sanToken: Parser[String] =
    """O-O-O""".r                        |  // queenside castling (before O-O)
    """O-O""".r                          |  // kingside castling
    """[a-h]x[a-h][18]=[QRBN]""".r      |  // pawn capture + promotion, e.g. exd8=Q
    """[a-h][18]=[QRBN]""".r            |  // pawn push + promotion, e.g. e8=Q
    """[KQRBN][a-h]?[1-8]?x?[a-h][1-8]""".r |  // piece move (+ optional disambig/capture)
    """[a-h]x[a-h][1-8]""".r            |  // pawn capture, e.g. exd5
    """[a-h][1-8]""".r                     // pawn push, e.g. e4

  // ── SAN → Move semantic resolution ──────────────────────────────────────────

  // [CLOSURE] - board captured from calling context, san replayed against it
  private def replaySanMoves(
    startBoard:   Board,
    sans:         List[String],
    initialBoard: Board
  ): Either[String, GameState] = // [MONAD]
    sans.foldLeft[Either[String, GameState]](
      Right(GameState(startBoard, MoveValidator.gameStatus(startBoard), Nil, initialBoard))
    ) { (stateOrErr, san) =>
      stateOrErr.flatMap { state => // [MONAD]
        resolveSan(state.board, san) match
          case Some(move) =>
            MoveValidator.applyMove(state.board, move) match
              case MoveSuccess(newBoard) =>
                val status = MoveValidator.gameStatus(newBoard)
                Right(GameState(newBoard, status, move :: state.history, state.initialBoard))
              case _ => Left(s"Move application failed: $san")
          case None => Left(s"Cannot resolve SAN move: $san")
      }
    }

  private def resolveSan(board: Board, san: String): Option[Move] = // [MONAD]
    san match
      case "O-O"   => resolveCastling(board, kingside = true)
      case "O-O-O" => resolveCastling(board, kingside = false)
      case s if s.contains('=') => resolvePromotion(board, s)
      case s                    => resolveNormalMove(board, s)

  private def resolveCastling(board: Board, kingside: Boolean): Option[Move] = // [MONAD]
    val rank     = if board.currentPlayer == Color.White then Rank.R1 else Rank.R8
    val destFile = if kingside then File.G else File.C
    MoveValidator.legalMoves(board).find { m =>
      m.from == Square(File.E, rank) && m.to == Square(destFile, rank)
    }

  private def resolvePromotion(board: Board, san: String): Option[Move] = // [MONAD]
    val promoRole: Option[Role] = san.last match
      case 'Q' => Some(Role.Queen)
      case 'R' => Some(Role.Rook)
      case 'B' => Some(Role.Bishop)
      case 'N' => Some(Role.Knight)
      case _   => None
    promoRole.flatMap { role =>
      val isCapture    = san.contains('x')
      val toSquareStr  = if isCapture then san.drop(2).take(2) else san.take(2)
      val fromFileChar = san.head
      Square.fromString(toSquareStr).flatMap { toSq =>
        MoveValidator.legalMoves(board).find { m =>
          m.to == toSq &&
          m.promotion.contains(role) &&
          board.pieceAt(m.from).exists(_.role == Role.Pawn) &&
          m.from.file.toString.equalsIgnoreCase(fromFileChar.toString)
        }
      }
    }

  // Dispatches to piece-move or pawn-move resolution
  private def resolveNormalMove(board: Board, san: String): Option[Move] = // [MONAD]
    if san.nonEmpty && san.head.isUpper then resolvePieceMove(board, san)
    else resolvePawnMove(board, san)

  // Resolves moves like "Nf3", "Bc4", "Nbd4", "R1e2", "Qxf7"
  private def resolvePieceMove(board: Board, san: String): Option[Move] = // [MONAD]
    val role: Option[Role] = san.head match
      case 'K' => Some(Role.King)
      case 'Q' => Some(Role.Queen)
      case 'R' => Some(Role.Rook)
      case 'B' => Some(Role.Bishop)
      case 'N' => Some(Role.Knight)
      case _   => None
    role.flatMap { r =>
      val noCapture = san.tail.replace("x", "")  // strip role letter and capture mark
      val toStr     = noCapture.takeRight(2)       // last 2 chars = target square
      val disambig  = noCapture.dropRight(2)       // leading chars = disambiguation (file, rank, or both)
      Square.fromString(toStr).flatMap { toSq =>
        val candidates = MoveValidator.legalMoves(board).filter { m =>
          m.to == toSq &&
          board.pieceAt(m.from).exists(p => p.role == r && p.color == board.currentPlayer)
        }
        disambig match
          case ""                                    => candidates.headOption
          case d if d.length == 1 && d.head.isLetter =>
            candidates.find(m => m.from.file.toString.equalsIgnoreCase(d))
          case d if d.length == 1 && d.head.isDigit  =>
            candidates.find(m => m.from.rankIdx == d.head.asDigit - 1)
          case d if d.length == 2                    =>
            Square.fromString(d).flatMap(fromSq => candidates.find(_.from == fromSq)) // [MONAD]
          case _                                     => candidates.headOption
      }
    }

  // Resolves pawn moves: "e4" (push) and "exd5" (capture)
  private def resolvePawnMove(board: Board, san: String): Option[Move] = // [MONAD]
    if san.contains('x') then
      val parts = san.split('x')
      if parts.length != 2 then None
      else
        val fromFileChar = parts(0).head
        Square.fromString(parts(1)).flatMap { toSq =>
          MoveValidator.legalMoves(board).find { m =>
            m.to == toSq &&
            board.pieceAt(m.from).exists(_.role == Role.Pawn) &&
            m.from.file.toString.equalsIgnoreCase(fromFileChar.toString)
          }
        }
    else
      Square.fromString(san).flatMap { toSq => // [MONAD]
        MoveValidator.legalMoves(board).find { m =>
          m.to == toSq && board.pieceAt(m.from).exists(_.role == Role.Pawn)
        }
      }
