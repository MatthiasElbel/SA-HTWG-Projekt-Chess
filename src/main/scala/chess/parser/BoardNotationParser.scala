package chess.parser

import chess.model.Board

// Common interface for all board notation parsers (FEN, PENG).
// Enables Dependency Injection: inject BoardNotationParser wherever Board parsing is needed.
trait BoardNotationParser:
  def parse(input: String): Either[String, Board]  // [MONAD]
  def serialize(board: Board): String
