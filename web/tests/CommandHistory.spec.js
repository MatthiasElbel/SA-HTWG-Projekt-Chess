import { describe, it, expect, beforeEach } from 'vitest'
import { CommandHistory, MoveCommand, GameMemento } from '../src/patterns/CommandHistory.js'

// ── GameMemento ──────────────────────────────────────────────────────────

describe('GameMemento', () => {
  const sampleState = { fen: 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1', status: 'InProgress', history: [] }

  it('should capture and restore state', () => {
    const memo = new GameMemento(sampleState)
    expect(memo.restore()).toEqual(sampleState)
  })

  it('should expose fen without full restore', () => {
    const memo = new GameMemento(sampleState)
    expect(memo.fen).toBe(sampleState.fen)
  })

  it('should deep-clone on construction so mutations do not affect the snapshot', () => {
    const state = { fen: 'start', status: 'InProgress', history: [] }
    const memo  = new GameMemento(state)
    state.fen   = 'mutated'
    state.history.push('e4')
    expect(memo.restore().fen).toBe('start')
    expect(memo.restore().history).toHaveLength(0)
  })

  it('should return independent copies on each restore()', () => {
    const memo = new GameMemento(sampleState)
    const a    = memo.restore()
    const b    = memo.restore()
    a.fen      = 'altered'
    expect(b.fen).toBe(sampleState.fen)
  })
})

// ── MoveCommand ──────────────────────────────────────────────────────────

describe('MoveCommand', () => {
  const before = { fen: 'start', status: 'InProgress', history: [] }
  const after  = { fen: 'after', status: 'InProgress', history: ['e2e4'] }

  it('should store notation, before and after states', () => {
    const cmd = new MoveCommand({ notation: 'e2e4', beforeState: before, afterState: after })
    expect(cmd.notation).toBe('e2e4')
    expect(cmd.beforeState.fen).toBe('start')
    expect(cmd.afterState.fen).toBe('after')
  })

  it('should allow lazy setAfterState', () => {
    const cmd = new MoveCommand({ notation: 'e2e4', beforeState: before, afterState: null })
    expect(cmd.afterState).toBeNull()
    cmd.setAfterState(after)
    expect(cmd.afterState?.fen).toBe('after')
  })

  it('should expose FEN shortcuts', () => {
    const cmd = new MoveCommand({ notation: 'e2e4', beforeState: before, afterState: after })
    expect(cmd.beforeFen).toBe('start')
    expect(cmd.afterFen).toBe('after')
  })

  it('should return null afterFen when no afterState is set', () => {
    const cmd = new MoveCommand({ notation: 'e2e4', beforeState: before, afterState: null })
    expect(cmd.afterFen).toBeNull()
  })
})

// ── CommandHistory ───────────────────────────────────────────────────────

describe('CommandHistory', () => {
  let history
  let makeCmd

  beforeEach(() => {
    history = new CommandHistory()
    makeCmd = (n) => new MoveCommand({
      notation:    n,
      beforeState: { fen: `before-${n}`, status: 'InProgress', history: [] },
      afterState:  { fen: `after-${n}`,  status: 'InProgress', history: [n] }
    })
  })

  it('should start empty', () => {
    expect(history.canUndo).toBe(false)
    expect(history.canRedo).toBe(false)
    expect(history.undoDepth).toBe(0)
    expect(history.redoDepth).toBe(0)
    expect(history.lastCommand).toBeNull()
  })

  it('should track undoDepth after execute', () => {
    history.execute(makeCmd('e2e4'))
    history.execute(makeCmd('e7e5'))
    expect(history.undoDepth).toBe(2)
    expect(history.canUndo).toBe(true)
    expect(history.canRedo).toBe(false)
  })

  it('should return the last command via lastCommand', () => {
    const cmd1 = makeCmd('e2e4')
    const cmd2 = makeCmd('e7e5')
    history.execute(cmd1)
    history.execute(cmd2)
    expect(history.lastCommand).toBe(cmd2)
  })

  it('should move command to redo stack on undo', () => {
    const cmd = makeCmd('e2e4')
    history.execute(cmd)
    const undone = history.undo()
    expect(undone).toBe(cmd)
    expect(history.canUndo).toBe(false)
    expect(history.canRedo).toBe(true)
    expect(history.redoDepth).toBe(1)
  })

  it('should move command back to undo stack on redo', () => {
    const cmd = makeCmd('e2e4')
    history.execute(cmd)
    history.undo()
    const redone = history.redo()
    expect(redone).toBe(cmd)
    expect(history.canRedo).toBe(false)
    expect(history.canUndo).toBe(true)
  })

  it('should return null from undo when stack is empty', () => {
    expect(history.undo()).toBeNull()
  })

  it('should return null from redo when nothing was undone', () => {
    expect(history.redo()).toBeNull()
  })

  it('should clear redo branch when a new command is executed after undo', () => {
    history.execute(makeCmd('e2e4'))
    history.execute(makeCmd('e7e5'))
    history.undo()
    expect(history.canRedo).toBe(true)

    history.execute(makeCmd('d2d4'))  // new branch
    expect(history.canRedo).toBe(false)
    expect(history.undoDepth).toBe(2)
  })

  it('should clear all history on clear()', () => {
    history.execute(makeCmd('e2e4'))
    history.execute(makeCmd('e7e5'))
    history.undo()
    history.clear()
    expect(history.canUndo).toBe(false)
    expect(history.canRedo).toBe(false)
    expect(history.lastCommand).toBeNull()
  })

  it('should undo and redo multiple levels correctly', () => {
    const cmds = ['e2e4', 'e7e5', 'd2d4', 'd7d5'].map(makeCmd)
    cmds.forEach(c => history.execute(c))

    expect(history.undoDepth).toBe(4)

    const u1 = history.undo()
    const u2 = history.undo()
    expect(u1.notation).toBe('d7d5')
    expect(u2.notation).toBe('d2d4')
    expect(history.undoDepth).toBe(2)
    expect(history.redoDepth).toBe(2)

    const r1 = history.redo()
    expect(r1.notation).toBe('d2d4')
    expect(history.undoDepth).toBe(3)
    expect(history.redoDepth).toBe(1)
  })
})
