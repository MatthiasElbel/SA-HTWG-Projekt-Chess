/**
 * Pinia Game Store — Singleton Pattern + Observer Pattern (Vue reactivity).
 *
 * Single source of truth for all game state.
 * Components observe reactive state; never mutate it directly.
 */
import { defineStore } from 'pinia'
import { ref, computed, markRaw } from 'vue'
import { apiService }    from '../services/apiService.js'
import { CommandHistory, MoveCommand } from '../patterns/CommandHistory.js'
import { parseFen, fenSide, computeCaptured, findPiece } from '../utils/fenUtils.js'
import { buildPgnString, extractMovesFromPgn }           from '../services/pgnImporter.js'
import { pseudoLegalMoves }                              from '../utils/moveGenerator.js'
import { sanToCoordinate }                               from '../utils/sanConverter.js'

export const useGameStore = defineStore('game', () => {

  // ── State ───────────────────────────────────────────────────────────────

  /** @type {import('vue').Ref<object|null>}  Raw GameState from the API */
  const gameState  = ref(null)

  /**
   * Command history for Undo/Redo (Memento + Command Pattern).
   *
   * NOTE: stored as a plain variable (not inside ref/reactive) with markRaw so
   * Vue's Proxy does not wrap it.  Private class fields (#past, #future) are
   * inaccessible through a Proxy — wrapping them would throw at runtime.
   * Reactivity for canUndo/canRedo is handled by the two refs below.
   */
  const cmdHistory = markRaw(new CommandHistory())

  /** Reactive mirrors of cmdHistory.canUndo / canRedo for template bindings */
  const canUndo = ref(false)
  const canRedo = ref(false)

  /** Sync the reactive mirrors after any command-history mutation */
  function syncCmdState() {
    canUndo.value = cmdHistory.canUndo
    canRedo.value = cmdHistory.canRedo
  }

  /** Currently selected square ('e2') or null */
  const selected   = ref(null)

  /** { from, to } of the last completed move, for board highlight */
  const lastMove   = ref(null)

  /** Whether the board is shown from black's perspective */
  const flipped    = ref(false)

  /** Loading flag — true while an API call is in flight */
  const loading    = ref(false)

  /** Latest error message for the UI */
  const error      = ref(null)

  /** Auto-save after every move */
  const autoSave   = ref(false)

  /** 'idle' | 'saving' | 'saved' | 'error' */
  const saveStatus = ref('idle')

  /** ID of the DB record for the current game session (null = not yet saved) */
  const sessionRecordId = ref(null)

  // ── Derived state ───────────────────────────────────────────────────────

  /** Square → piece map from current FEN */
  const board = computed(() =>
    gameState.value ? parseFen(gameState.value.fen) : {}
  )

  /** Ordered move list from the backend */
  const moveHistory = computed(() => gameState.value?.history ?? [])

  /** 'white' | 'black' — whose turn it is */
  const currentSide = computed(() =>
    gameState.value ? fenSide(gameState.value.fen) : 'white'
  )

  /** 'InProgress' | 'Check' | 'Checkmate' | 'Stalemate' | 'Draw' */
  const status = computed(() => gameState.value?.status ?? 'InProgress')

  const isGameOver = computed(() =>
    ['Checkmate', 'Stalemate', 'Draw'].includes(status.value)
  )

  /** Captured pieces + material advantage */
  const captured = computed(() =>
    gameState.value
      ? computeCaptured(gameState.value.fen)
      : { whiteCaptured: [], blackCaptured: [], materialDiff: 0 }
  )

  /** Live PGN constructed client-side (instant update after every move) */
  const livePgn = computed(() => buildPgnString(moveHistory.value))

  /** Square of the king in check (or null) */
  const checkedKingSquare = computed(() => {
    if (status.value !== 'Check' && status.value !== 'Checkmate') return null
    const king = currentSide.value === 'white' ? 'K' : 'k'
    return findPiece(board.value, king)
  })

  /**
   * Set of pseudo-legal destination squares for the currently selected piece.
   * Used by ChessBoard to render move-hint dots/rings.
   */
  const legalMoveHints = computed(() => {
    if (!selected.value || !gameState.value || isGameOver.value) return new Set()
    const fenParts = gameState.value.fen.split(' ')
    const epSquare = fenParts[3] !== '-' ? fenParts[3] : null
    const moves    = pseudoLegalMoves(board.value, selected.value, currentSide.value, epSquare)
    return new Set(moves)
  })

  // ── Helpers ─────────────────────────────────────────────────────────────

  function clearSelection() { selected.value = null }

  function updateLastMove(notation) {
    lastMove.value = notation.length >= 4
      ? { from: notation.slice(0, 2), to: notation.slice(2, 4) }
      : null
  }

  function setError(msg) { error.value = msg }
  function clearError()  { error.value = null }

  // ── Actions ─────────────────────────────────────────────────────────────

  /** Load current game state from the backend on app startup */
  async function fetchState() {
    loading.value = true
    try {
      gameState.value = await apiService.getState()
      clearError()
    } catch (e) {
      setError(e.message)
    } finally {
      loading.value = false
    }
  }

  /**
   * Submit a move (notation = "e2e4", "Nf3", "a7a8Q" …).
   * Follows the Command Pattern: creates a MoveCommand, executes it,
   * and records it in the history for future undo/redo.
   * @param {string} notation
   * @returns {Promise<boolean>} true on success
   */
  async function makeMove(notation) {
    if (!gameState.value || isGameOver.value) return false
    loading.value = true
    clearError()

    const beforeState = JSON.parse(JSON.stringify(gameState.value))
    const cmd = new MoveCommand({ notation, beforeState, afterState: null })

    try {
      const result = await apiService.makeMove(notation)
      cmd.setAfterState(result)
      cmdHistory.execute(cmd)
      syncCmdState()
      gameState.value = result
      updateLastMove(notation)
      clearSelection()
      if (autoSave.value) autoSaveGame()
      return true
    } catch (e) {
      setError(e.message)
      return false
    } finally {
      loading.value = false
    }
  }

  /** Undo the last move using the Memento stored in the Command */
  async function undoMove() {
    if (!cmdHistory.canUndo) return
    loading.value = true
    clearError()
    const cmd = cmdHistory.undo()
    syncCmdState()
    try {
      await apiService.loadFen(cmd.beforeFen)    // sync backend position
      gameState.value = cmd.beforeState           // restore full state (history etc.)
      const prev = cmdHistory.lastCommand
      lastMove.value = prev
        ? { from: prev.notation.slice(0, 2), to: prev.notation.slice(2, 4) }
        : null
      clearSelection()
    } catch (e) {
      cmdHistory.redo()                           // rollback the undo
      syncCmdState()
      setError(e.message)
    } finally {
      loading.value = false
    }
  }

  /** Redo a previously undone move */
  async function redoMove() {
    if (!cmdHistory.canRedo) return
    loading.value = true
    clearError()
    const cmd = cmdHistory.redo()
    syncCmdState()
    try {
      await apiService.loadFen(cmd.afterFen)
      gameState.value = cmd.afterState
      updateLastMove(cmd.notation)
      clearSelection()
    } catch (e) {
      cmdHistory.undo()                           // rollback the redo
      syncCmdState()
      setError(e.message)
    } finally {
      loading.value = false
    }
  }

  /** Reset to a fresh starting position */
  async function resetGame() {
    loading.value = true
    clearError()
    try {
      gameState.value   = await apiService.resetGame()
      cmdHistory.clear()
      syncCmdState()
      lastMove.value    = null
      sessionRecordId.value = null
      clearSelection()
    } catch (e) {
      setError(e.message)
    } finally {
      loading.value = false
    }
  }

  /**
   * Load a saved game record: restore the board position AND the move history
   * so that livePgn and the Zugfolge panel both reflect the loaded game.
   */
  async function loadGameRecord(fen, moves) {
    const result = await loadFen(fen)
    if (result.ok && moves?.length) {
      gameState.value = { ...gameState.value, history: moves }
    }
    return result
  }

  /**
   * Load a position by FEN string.
   * Clears command history because undo/redo across FEN loads is undefined.
   */
  async function loadFen(fen) {
    loading.value = true
    clearError()
    try {
      gameState.value = await apiService.loadFen(fen)
      cmdHistory.clear()
      syncCmdState()
      lastMove.value  = null
      clearSelection()
      return { ok: true }
    } catch (e) {
      setError(e.message)
      return { ok: false, error: e.message }
    } finally {
      loading.value = false
    }
  }

  /**
   * Import a PGN string: parse moves and replay them one by one.
   * Emits progress so the caller can show a spinner.
   * @param {string} pgn
   * @returns {Promise<{ ok: boolean, applied: number, total: number, error: string|null }>}
   */
  async function importPgn(pgn) {
    const { moves, error: parseError } = extractMovesFromPgn(pgn)
    if (parseError && moves.length === 0) {
      return { ok: false, applied: 0, total: 0, error: parseError }
    }

    await resetGame()
    let applied = 0

    for (const mv of moves) {
      // Convert SAN → coordinate notation using the current board position.
      // Falls back to the raw token so coordinate-notation PGN also works.
      const fen        = gameState.value?.fen ?? null
      const coordMove  = fen ? (sanToCoordinate(mv, fen) ?? mv) : mv

      const ok = await makeMove(coordMove)
      if (!ok) {
        return {
          ok:    false,
          applied,
          total: moves.length,
          error: `Move ${applied + 1} failed: "${mv}"${coordMove !== mv ? ` (converted to "${coordMove}")` : ''}`
        }
      }
      applied++
    }

    return { ok: true, applied, total: moves.length, error: null }
  }

  /**
   * Fetch the canonical PGN string from the backend and return it.
   * (The livePgn computed is client-built; this one is server-formatted.)
   */
  async function fetchPgn() {
    const { pgn } = await apiService.getPgn()
    return pgn
  }

  /**
   * Fetch the canonical FEN string from the backend.
   */
  async function fetchFen() {
    const { fen } = await apiService.getFen()
    return fen
  }

  /**
   * Manual save: always creates a new record (explicit snapshot).
   */
  async function saveGame() {
    if (!gameState.value) return null
    saveStatus.value = 'saving'
    try {
      const record = await apiService.saveGame(
        gameState.value.fen,
        gameState.value.history ?? [],
        gameState.value.status ?? 'InProgress',
        livePgn.value
      )
      saveStatus.value = 'saved'
      setTimeout(() => { if (saveStatus.value === 'saved') saveStatus.value = 'idle' }, 2500)
      return record
    } catch {
      saveStatus.value = 'error'
      setTimeout(() => { saveStatus.value = 'idle' }, 2500)
      return null
    }
  }

  /**
   * Auto-save: creates one record per session, then updates it on each move.
   * This keeps the DB clean — 1 record per game session, not 1 per move.
   */
  async function autoSaveGame() {
    if (!gameState.value) return
    const fen    = gameState.value.fen
    const moves  = gameState.value.history ?? []
    const status = gameState.value.status ?? 'InProgress'
    const pgn = livePgn.value
    try {
      if (sessionRecordId.value) {
        await apiService.updateGame(sessionRecordId.value, fen, moves, status, pgn)
      } else {
        const record = await apiService.saveGame(fen, moves, status, pgn)
        sessionRecordId.value = record.id
      }
    } catch { /* silent — auto-save failure should not interrupt gameplay */ }
  }

  return {
    // State
    gameState, selected, lastMove, flipped, loading, error,
    autoSave, saveStatus, sessionRecordId,
    // Derived
    board, moveHistory, currentSide, status, isGameOver,
    captured, livePgn, checkedKingSquare, legalMoveHints, canUndo, canRedo,
    // Actions
    fetchState, makeMove, undoMove, redoMove,
    resetGame, loadFen, loadGameRecord, importPgn, fetchPgn, fetchFen,
    saveGame, clearSelection, clearError
  }
})
