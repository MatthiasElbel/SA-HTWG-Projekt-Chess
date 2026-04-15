/**
 * Design Patterns: Command + Memento
 *
 *  GameMemento   — captures and restores a snapshot of GameState
 *  MoveCommand   — encapsulates a single move action with before/after mementos
 *  CommandHistory — manages the undo/redo stacks
 *
 * Usage:
 *   const history = new CommandHistory()
 *
 *   // After a successful move:
 *   const cmd = new MoveCommand({ notation: 'e2e4', beforeState, afterState })
 *   history.execute(cmd)
 *
 *   // Undo:
 *   const cmd = history.undo()         // returns MoveCommand
 *   restoreState(cmd.beforeState)
 *
 *   // Redo:
 *   const cmd = history.redo()
 *   restoreState(cmd.afterState)
 */

// ── Memento ───────────────────────────────────────────────────────────────

export class GameMemento {
  /** @type {object} frozen deep copy of GameState */
  #snapshot

  /** @param {object} state  GameState returned by the API */
  constructor(state) {
    this.#snapshot = Object.freeze(JSON.parse(JSON.stringify(state)))
  }

  /**
   * Return a mutable deep clone of the captured state.
   * The caller may mutate the result; the internal snapshot stays immutable.
   */
  restore() {
    return JSON.parse(JSON.stringify(this.#snapshot))
  }

  /** Convenience: expose the FEN without a full clone */
  get fen() { return this.#snapshot.fen }
}

// ── Command ───────────────────────────────────────────────────────────────

export class MoveCommand {
  /**
   * @param {object} opts
   * @param {string} opts.notation    Move string sent to the API, e.g. "e2e4"
   * @param {object} opts.beforeState GameState snapshot before the move
   * @param {object} opts.afterState  GameState snapshot after the move
   */
  constructor({ notation, beforeState, afterState }) {
    this.notation    = notation
    this.beforeMemo  = new GameMemento(beforeState)
    this.afterMemo   = afterState ? new GameMemento(afterState) : null
  }

  /** Call once the API has returned the new state */
  setAfterState(state) {
    this.afterMemo = new GameMemento(state)
  }

  get beforeState() { return this.beforeMemo.restore() }
  get afterState()  { return this.afterMemo?.restore() ?? null }
  get beforeFen()   { return this.beforeMemo.fen }
  get afterFen()    { return this.afterMemo?.fen ?? null }
}

// ── CommandHistory ─────────────────────────────────────────────────────────

export class CommandHistory {
  /** @type {MoveCommand[]} */
  #past   = []
  /** @type {MoveCommand[]} */
  #future = []

  /**
   * Record a successfully executed command.
   * Executing a new command always clears the redo branch.
   * @param {MoveCommand} command
   */
  execute(command) {
    this.#past.push(command)
    this.#future = []
  }

  /**
   * Undo the last command.
   * @returns {MoveCommand|null} the undone command, or null if nothing to undo
   */
  undo() {
    if (!this.canUndo) return null
    const cmd = this.#past.pop()
    this.#future.push(cmd)
    return cmd
  }

  /**
   * Redo the last undone command.
   * @returns {MoveCommand|null} the redone command, or null if nothing to redo
   */
  redo() {
    if (!this.canRedo) return null
    const cmd = this.#future.pop()
    this.#past.push(cmd)
    return cmd
  }

  /** Remove all history */
  clear() {
    this.#past   = []
    this.#future = []
  }

  get canUndo()    { return this.#past.length > 0 }
  get canRedo()    { return this.#future.length > 0 }
  get undoDepth()  { return this.#past.length }
  get redoDepth()  { return this.#future.length }

  /** The most recently executed command (top of undo stack), or null */
  get lastCommand() { return this.#past.at(-1) ?? null }
}
