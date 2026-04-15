import { describe, it, expect, vi, beforeEach } from 'vitest'
import { setActivePinia, createPinia }           from 'pinia'
import { useGameStore }                          from '../src/store/gameStore.js'

// ── Mock the API service ──────────────────────────────────────────────────

vi.mock('../src/services/apiService.js', () => ({
  apiService: {
    getState:  vi.fn(),
    makeMove:  vi.fn(),
    resetGame: vi.fn(),
    loadFen:   vi.fn(),
    getFen:    vi.fn(),
    getPgn:    vi.fn()
  }
}))

// Import after mock so we get the mocked version
import { apiService } from '../src/services/apiService.js'

const START_FEN   = 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1'
const AFTER_E4    = 'rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1'

const startState  = { fen: START_FEN, status: 'InProgress', history: [] }
const afterE4     = { fen: AFTER_E4,  status: 'InProgress', history: ['e2e4'] }
const afterE4E5   = {
  fen:     'rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq e6 0 2',
  status:  'InProgress',
  history: ['e2e4', 'e7e5']
}

// ── Tests ─────────────────────────────────────────────────────────────────

describe('useGameStore', () => {

  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  // ── initial state ────────────────────────────────────────────────────────

  it('should start with null gameState', () => {
    const store = useGameStore()
    expect(store.gameState).toBeNull()
    expect(store.canUndo).toBe(false)
    expect(store.canRedo).toBe(false)
    expect(store.isGameOver).toBe(false)
  })

  // ── fetchState ───────────────────────────────────────────────────────────

  it('should fetch and apply state', async () => {
    apiService.getState.mockResolvedValue(startState)
    const store = useGameStore()
    await store.fetchState()
    expect(store.gameState).toEqual(startState)
    expect(store.status).toBe('InProgress')
    expect(store.currentSide).toBe('white')
  })

  it('should set error when fetchState fails', async () => {
    apiService.getState.mockRejectedValue(new Error('Network error'))
    const store = useGameStore()
    await store.fetchState()
    expect(store.error).toBe('Network error')
    expect(store.gameState).toBeNull()
  })

  // ── makeMove ─────────────────────────────────────────────────────────────

  it('should update game state on successful move', async () => {
    apiService.getState.mockResolvedValue(startState)
    apiService.makeMove.mockResolvedValue(afterE4)

    const store = useGameStore()
    await store.fetchState()
    const ok = await store.makeMove('e2e4')

    expect(ok).toBe(true)
    expect(store.gameState).toEqual(afterE4)
    expect(store.moveHistory).toEqual(['e2e4'])
    expect(store.lastMove).toEqual({ from: 'e2', to: 'e4' })
    expect(store.selected).toBeNull()
    expect(store.canUndo).toBe(true)
    expect(store.canRedo).toBe(false)
  })

  it('should set error and return false on illegal move', async () => {
    apiService.getState.mockResolvedValue(startState)
    apiService.makeMove.mockRejectedValue(new Error('Illegal move'))

    const store = useGameStore()
    await store.fetchState()
    const ok = await store.makeMove('e2e9')

    expect(ok).toBe(false)
    expect(store.error).toBe('Illegal move')
    expect(store.gameState).toEqual(startState)   // unchanged
    expect(store.canUndo).toBe(false)
  })

  it('should return false when game is over', async () => {
    const mateState = { fen: START_FEN, status: 'Checkmate', history: [] }
    apiService.getState.mockResolvedValue(mateState)

    const store = useGameStore()
    await store.fetchState()
    const ok = await store.makeMove('e2e4')

    expect(ok).toBe(false)
    expect(apiService.makeMove).not.toHaveBeenCalled()
  })

  // ── undoMove ─────────────────────────────────────────────────────────────

  it('should undo to previous state', async () => {
    apiService.getState.mockResolvedValue(startState)
    apiService.makeMove.mockResolvedValue(afterE4)
    apiService.loadFen.mockResolvedValue(startState)

    const store = useGameStore()
    await store.fetchState()
    await store.makeMove('e2e4')

    expect(store.canUndo).toBe(true)
    await store.undoMove()

    expect(store.gameState).toEqual(startState)
    expect(store.canUndo).toBe(false)
    expect(store.canRedo).toBe(true)
    expect(apiService.loadFen).toHaveBeenCalledWith(START_FEN)
  })

  it('should do nothing when canUndo is false', async () => {
    const store = useGameStore()
    await store.undoMove()
    expect(apiService.loadFen).not.toHaveBeenCalled()
  })

  // ── redoMove ─────────────────────────────────────────────────────────────

  it('should redo the undone move', async () => {
    apiService.getState.mockResolvedValue(startState)
    apiService.makeMove.mockResolvedValue(afterE4)
    apiService.loadFen
      .mockResolvedValueOnce(startState)  // called by undo
      .mockResolvedValueOnce(afterE4)     // called by redo

    const store = useGameStore()
    await store.fetchState()
    await store.makeMove('e2e4')
    await store.undoMove()

    expect(store.canRedo).toBe(true)
    await store.redoMove()

    expect(store.gameState).toEqual(afterE4)
    expect(store.canRedo).toBe(false)
    expect(store.canUndo).toBe(true)
    expect(store.lastMove).toEqual({ from: 'e2', to: 'e4' })
  })

  // ── resetGame ────────────────────────────────────────────────────────────

  it('should reset game and clear history', async () => {
    apiService.getState.mockResolvedValue(startState)
    apiService.makeMove.mockResolvedValue(afterE4)
    apiService.resetGame.mockResolvedValue(startState)

    const store = useGameStore()
    await store.fetchState()
    await store.makeMove('e2e4')

    await store.resetGame()

    expect(store.gameState).toEqual(startState)
    expect(store.canUndo).toBe(false)
    expect(store.lastMove).toBeNull()
    expect(store.selected).toBeNull()
  })

  // ── loadFen ───────────────────────────────────────────────────────────────

  it('should load a FEN and clear history', async () => {
    const custom = { fen: AFTER_E4, status: 'InProgress', history: [] }
    apiService.loadFen.mockResolvedValue(custom)

    const store = useGameStore()
    const result = await store.loadFen(AFTER_E4)

    expect(result.ok).toBe(true)
    expect(store.gameState).toEqual(custom)
    expect(store.canUndo).toBe(false)
  })

  it('should return error on invalid FEN', async () => {
    apiService.loadFen.mockRejectedValue(new Error('Invalid FEN'))
    const store  = useGameStore()
    const result = await store.loadFen('not-a-fen')
    expect(result.ok).toBe(false)
    expect(result.error).toBe('Invalid FEN')
  })

  // ── computed: board ────────────────────────────────────────────────────────

  it('should compute board from FEN', async () => {
    apiService.getState.mockResolvedValue(startState)
    const store = useGameStore()
    await store.fetchState()
    expect(store.board['e1']).toBe('K')
    expect(store.board['e8']).toBe('k')
  })

  // ── computed: captured ─────────────────────────────────────────────────────

  it('should have empty captured in start position', async () => {
    apiService.getState.mockResolvedValue(startState)
    const store = useGameStore()
    await store.fetchState()
    expect(store.captured.whiteCaptured).toHaveLength(0)
    expect(store.captured.blackCaptured).toHaveLength(0)
    expect(store.captured.materialDiff).toBe(0)
  })

  // ── computed: livePgn ─────────────────────────────────────────────────────

  it('should produce livePgn from history', async () => {
    apiService.getState.mockResolvedValue(startState)
    apiService.makeMove
      .mockResolvedValueOnce(afterE4)
      .mockResolvedValueOnce(afterE4E5)

    const store = useGameStore()
    await store.fetchState()
    await store.makeMove('e2e4')
    await store.makeMove('e7e5')

    expect(store.livePgn).toContain('1. e2e4 e7e5')
  })

  // ── clearSelection / clearError ────────────────────────────────────────────

  it('should clear selected on clearSelection', () => {
    const store   = useGameStore()
    store.selected = 'e2'
    store.clearSelection()
    expect(store.selected).toBeNull()
  })

  it('should clear error on clearError', async () => {
    apiService.getState.mockRejectedValue(new Error('oops'))
    const store = useGameStore()
    await store.fetchState()
    expect(store.error).toBe('oops')
    store.clearError()
    expect(store.error).toBeNull()
  })
})
