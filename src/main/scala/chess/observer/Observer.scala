package chess.observer

import chess.model.GameState

trait Observer:
  def update(state: GameState): Unit
