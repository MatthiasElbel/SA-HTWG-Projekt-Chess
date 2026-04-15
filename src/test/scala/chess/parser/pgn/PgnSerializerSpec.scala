package chess.parser.pgn

import chess.controller.ChessController
import chess.model.*
import org.scalatest.wordspec.AnyWordSpec
import org.scalatest.matchers.should.Matchers

class PgnSerializerSpec extends AnyWordSpec with Matchers:

  /** Replay moves through a fresh ChessController; return final GameState. */
  private def playMoves(moves: String*): GameState =
    val ctrl = new ChessController()
    moves.foreach(ctrl.processMove)
    ctrl.currentState

  /** Load a custom board, then replay moves; return final GameState. */
  private def playFrom(board: Board, moves: String*): GameState =
    val ctrl = new ChessController()
    ctrl.loadBoard(board)
    moves.foreach(ctrl.processMove)
    ctrl.currentState

  private val noCastling = CastlingRights(false, false, false, false)

  // ── PGN Headers ──────────────────────────────────────────────────────────

  "PgnSerializer.serialize" when {

    "serializing headers" should {

      "include an [Event] header" in {
        PgnSerializer.serialize(playMoves()) should include ("[Event")
      }

      "include a [Site] header" in {
        PgnSerializer.serialize(playMoves()) should include ("[Site")
      }

      "include [White] and [Black] headers" in {
        val pgn = PgnSerializer.serialize(playMoves())
        pgn should include ("[White")
        pgn should include ("[Black")
      }

      "include a [Date] header in YYYY.MM.DD format" in {
        val pgn = PgnSerializer.serialize(playMoves())
        pgn should include ("[Date")
        pgn should fullyMatch regex """(?s).*\[Date "\d{4}\.\d{2}\.\d{2}"\].*"""
      }

      "include a [Result] header" in {
        PgnSerializer.serialize(playMoves()) should include ("[Result")
      }
    }

    // ── Result tokens ────────────────────────────────────────────────────────

    "serializing the result" should {

      "emit '[Result \"*\"]' for an InProgress game" in {
        PgnSerializer.serialize(playMoves()) should include ("[Result \"*\"]")
      }

      "append '*' as the final move-list token for an InProgress game" in {
        val pgn = PgnSerializer.serialize(playMoves("e2e4"))
        pgn.trim should endWith ("*")
      }

      "emit '[Result \"0-1\"]' when Black wins by Checkmate (Fool's Mate)" in {
        // 1.f3 e5 2.g4 Qh4#
        val state = playMoves("f2f3", "e7e5", "g2g4", "d8h4")
        state.status shouldBe GameStatus.Checkmate
        PgnSerializer.serialize(state) should include ("[Result \"0-1\"]")
      }

      "emit '[Result \"1-0\"]' when White wins by Checkmate (Scholar's Mate)" in {
        // 1.e4 e5 2.Bc4 Nc6 3.Qh5 Nf6 4.Qxf7#
        val state = playMoves("e2e4", "e7e5", "f1c4", "b8c6", "d1h5", "g8f6", "h5f7")
        state.status shouldBe GameStatus.Checkmate
        PgnSerializer.serialize(state) should include ("[Result \"1-0\"]")
      }

      "emit '[Result \"1/2-1/2\"]' for Draw by 50-move rule" in {
        val board = Board(
          pieces = Map(
            Square(File.E, Rank.R1) -> Piece(Role.King, Color.White),
            Square(File.E, Rank.R8) -> Piece(Role.King, Color.Black)
          ),
          currentPlayer   = Color.White,
          enPassantTarget = None,
          castlingRights  = noCastling,
          halfMoveClock   = 100,
          fullMoveNumber  = 51
        )
        val state = GameState(board, GameStatus.Draw, Nil)
        PgnSerializer.serialize(state) should include ("[Result \"1/2-1/2\"]")
      }

      "emit '[Result \"1/2-1/2\"]' for Stalemate" in {
        // Black king on a8, White queen on b6, White king on c6 — Black to move
        val board = Board(
          pieces = Map(
            Square(File.A, Rank.R8) -> Piece(Role.King,  Color.Black),
            Square(File.B, Rank.R6) -> Piece(Role.Queen, Color.White),
            Square(File.C, Rank.R6) -> Piece(Role.King,  Color.White)
          ),
          currentPlayer   = Color.Black,
          enPassantTarget = None,
          castlingRights  = noCastling,
          halfMoveClock   = 0,
          fullMoveNumber  = 10
        )
        val state = GameState(board, GameStatus.Stalemate, Nil)
        PgnSerializer.serialize(state) should include ("[Result \"1/2-1/2\"]")
      }
    }

    // ── Move list ────────────────────────────────────────────────────────────

    "serializing moves" should {

      "produce only headers and '*' for a game with no moves" in {
        val pgn = PgnSerializer.serialize(playMoves())
        pgn should include ("*")
        pgn should not include "1."
      }

      "produce '1. e4' for a single White pawn move e2e4" in {
        PgnSerializer.serialize(playMoves("e2e4")) should include ("1. e4")
      }

      "produce '1. e4 e5' after e2e4 then e7e5" in {
        PgnSerializer.serialize(playMoves("e2e4", "e7e5")) should include ("1. e4 e5")
      }

      "produce '1. e4 e5 2. Nf3' after three half-moves" in {
        PgnSerializer.serialize(
          playMoves("e2e4", "e7e5", "g1f3")
        ) should include ("1. e4 e5 2. Nf3")
      }

      "number move pairs correctly across multiple moves" in {
        // 1.e4 e5 2.Nf3 Nc6 3.Bc4
        val pgn = PgnSerializer.serialize(
          playMoves("e2e4", "e7e5", "g1f3", "b8c6", "f1c4")
        )
        pgn should include ("1. e4 e5")
        pgn should include ("2. Nf3 Nc6")
        pgn should include ("3. Bc4")
      }
    }

    // ── SAN annotations ──────────────────────────────────────────────────────

    "serializing check and checkmate" should {

      "annotate a check-giving move with '+'" in {
        // Queen e1→e7 gives check to Black king on e8
        val board = Board(
          pieces = Map(
            Square(File.E, Rank.R1) -> Piece(Role.Queen, Color.White),
            Square(File.H, Rank.R2) -> Piece(Role.King,  Color.White),
            Square(File.E, Rank.R8) -> Piece(Role.King,  Color.Black)
          ),
          currentPlayer   = Color.White,
          enPassantTarget = None,
          castlingRights  = noCastling,
          halfMoveClock   = 0,
          fullMoveNumber  = 1
        )
        val state = playFrom(board, "e1e7")
        state.status shouldBe GameStatus.Check
        val pgn = PgnSerializer.serialize(state)
        pgn should include ("+")
        pgn should not include ("#")
      }

      "annotate a checkmate-giving move with '#' (Fool's Mate)" in {
        val state = playMoves("f2f3", "e7e5", "g2g4", "d8h4")
        val pgn = PgnSerializer.serialize(state)
        pgn should include ("#")
        pgn should not include ("Qh4+")
      }

      "not use '#' for a mere check" in {
        val board = Board(
          pieces = Map(
            Square(File.E, Rank.R1) -> Piece(Role.Queen, Color.White),
            Square(File.H, Rank.R2) -> Piece(Role.King,  Color.White),
            Square(File.E, Rank.R8) -> Piece(Role.King,  Color.Black)
          ),
          currentPlayer   = Color.White,
          enPassantTarget = None,
          castlingRights  = noCastling,
          halfMoveClock   = 0,
          fullMoveNumber  = 1
        )
        val state = playFrom(board, "e1e7")
        PgnSerializer.serialize(state) should not include "#"
      }
    }

    // ── Special moves ────────────────────────────────────────────────────────

    "serializing castling" should {

      "serialize White kingside castling as 'O-O'" in {
        // 1.e4 e5 2.Nf3 Nc6 3.Be2 d6 4.O-O
        val state = playMoves("e2e4", "e7e5", "g1f3", "b8c6", "f1e2", "d7d6", "e1g1")
        PgnSerializer.serialize(state) should include ("O-O")
      }

      "not produce 'O-O-O' when only kingside castling was played" in {
        val state = playMoves("e2e4", "e7e5", "g1f3", "b8c6", "f1e2", "d7d6", "e1g1")
        val pgn   = PgnSerializer.serialize(state)
        // remove every O-O occurrence, none of what's left should be O-O-O
        pgn.replace("O-O", "") should not include "O-O"
      }

      "serialize White queenside castling as 'O-O-O'" in {
        // 1.d4 d5 2.Nc3 Nc6 3.Bf4 Bf5 4.Qd2 Qd7 5.O-O-O
        val state = playMoves(
          "d2d4", "d7d5",
          "b1c3", "b8c6",
          "c1f4", "c8f5",
          "d1d2", "d8d7",
          "e1c1"
        )
        PgnSerializer.serialize(state) should include ("O-O-O")
      }
    }

    "serializing promotions" should {

      "serialize pawn promotion to Queen as 'e8=Q'" in {
        val board = Board(
          pieces = Map(
            Square(File.E, Rank.R7) -> Piece(Role.Pawn, Color.White),
            Square(File.A, Rank.R1) -> Piece(Role.King, Color.White),
            Square(File.H, Rank.R8) -> Piece(Role.King, Color.Black)
          ),
          currentPlayer   = Color.White,
          enPassantTarget = None,
          castlingRights  = noCastling,
          halfMoveClock   = 0,
          fullMoveNumber  = 1
        )
        val state = playFrom(board, "e7e8Q")
        PgnSerializer.serialize(state) should include ("e8=Q")
      }

      "serialize pawn promotion to Rook as 'e8=R'" in {
        val board = Board(
          pieces = Map(
            Square(File.E, Rank.R7) -> Piece(Role.Pawn, Color.White),
            Square(File.A, Rank.R1) -> Piece(Role.King, Color.White),
            Square(File.H, Rank.R8) -> Piece(Role.King, Color.Black)
          ),
          currentPlayer   = Color.White,
          enPassantTarget = None,
          castlingRights  = noCastling,
          halfMoveClock   = 0,
          fullMoveNumber  = 1
        )
        val state = playFrom(board, "e7e8R")
        PgnSerializer.serialize(state) should include ("e8=R")
      }
    }

    "serializing captures" should {

      "serialize a pawn capture as 'exd5'" in {
        // 1.e4 d5 2.exd5
        val state = playMoves("e2e4", "d7d5", "e4d5")
        PgnSerializer.serialize(state) should include ("exd5")
      }

      "serialize a piece capture as 'Nxe5'" in {
        // 1.e4 e5 2.Nf3 Nc6 3.Nxe5
        val state = playMoves("e2e4", "e7e5", "g1f3", "b8c6", "f3e5")
        PgnSerializer.serialize(state) should include ("Nxe5")
      }
    }

    // ── Disambiguation ───────────────────────────────────────────────────────

    "disambiguating pieces" should {

      "add file prefix when two rooks on same rank can reach the same square (Rae1)" in {
        // White rooks on a1 and h1; both can reach e1 — move a1→e1 must be 'Rae1'
        val board = Board(
          pieces = Map(
            Square(File.A, Rank.R1) -> Piece(Role.Rook, Color.White),
            Square(File.H, Rank.R1) -> Piece(Role.Rook, Color.White),
            Square(File.D, Rank.R5) -> Piece(Role.King, Color.White),
            Square(File.D, Rank.R8) -> Piece(Role.King, Color.Black)
          ),
          currentPlayer   = Color.White,
          enPassantTarget = None,
          castlingRights  = noCastling,
          halfMoveClock   = 0,
          fullMoveNumber  = 1
        )
        val state = playFrom(board, "a1e1")
        PgnSerializer.serialize(state) should include ("Rae1")
      }

      "add rank prefix when two rooks on same file can reach the same square (R1e2)" in {
        // White rooks on e1 and e3; both can reach e2 — move e1→e2 must be 'R1e2'
        val board = Board(
          pieces = Map(
            Square(File.E, Rank.R1) -> Piece(Role.Rook, Color.White),
            Square(File.E, Rank.R3) -> Piece(Role.Rook, Color.White),
            Square(File.D, Rank.R6) -> Piece(Role.King, Color.White),
            Square(File.H, Rank.R6) -> Piece(Role.King, Color.Black)
          ),
          currentPlayer   = Color.White,
          enPassantTarget = None,
          castlingRights  = noCastling,
          halfMoveClock   = 0,
          fullMoveNumber  = 1
        )
        val state = playFrom(board, "e1e2")
        PgnSerializer.serialize(state) should include ("R1e2")
      }

      "add file prefix when two knights on same rank can reach the same square (Nbd4)" in {
        // Knights on b3 and f3; both can go to d4 — move b3→d4 must be 'Nbd4'
        val board = Board(
          pieces = Map(
            Square(File.B, Rank.R3) -> Piece(Role.Knight, Color.White),
            Square(File.F, Rank.R3) -> Piece(Role.Knight, Color.White),
            Square(File.D, Rank.R6) -> Piece(Role.King,   Color.White),
            Square(File.H, Rank.R6) -> Piece(Role.King,   Color.Black)
          ),
          currentPlayer   = Color.White,
          enPassantTarget = None,
          castlingRights  = noCastling,
          halfMoveClock   = 0,
          fullMoveNumber  = 1
        )
        val state = playFrom(board, "b3d4")
        PgnSerializer.serialize(state) should include ("Nbd4")
      }
    }
  }
