import { describe, it, expect } from 'vitest'
import { pseudoLegalMoves }      from '../src/utils/moveGenerator.js'
import { parseFen }              from '../src/utils/fenUtils.js'

const START_FEN  = 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1'
const EMPTY_FEN  = '8/8/8/8/8/8/8/8 w - - 0 1'
const AFTER_E4   = 'rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1'

// ── Pawn ─────────────────────────────────────────────────────────────────

describe('pseudoLegalMoves — Pawn', () => {
  it('white pawn on e2 can push to e3 and e4', () => {
    const board = parseFen(START_FEN)
    const moves = pseudoLegalMoves(board, 'e2', 'white')
    expect(moves).toContain('e3')
    expect(moves).toContain('e4')
    expect(moves).toHaveLength(2)
  })

  it('white pawn blocked on e3 can only push to e4', () => {
    const fen   = 'rnbqkbnr/pppp1ppp/8/4p3/8/4P3/PPPP1PPP/RNBQKBNR w KQkq - 0 2'
    const board = parseFen(fen)
    const moves = pseudoLegalMoves(board, 'e3', 'white')
    expect(moves).toContain('e4')
    expect(moves).not.toContain('e5')   // blocked by black pawn on e5
  })

  it('white pawn on e4 with opponent on d5 includes diagonal capture', () => {
    const fen   = 'rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2'
    const board = parseFen(fen)
    const moves = pseudoLegalMoves(board, 'e4', 'white')
    expect(moves).toContain('d5')   // capture
    expect(moves).toContain('e5')   // push
  })

  it('white pawn does not capture own piece', () => {
    const fen   = '8/8/8/8/3PP3/8/8/8 w - - 0 1'  // two white pawns d4,e4
    const board = parseFen(fen)
    const moves = pseudoLegalMoves(board, 'd4', 'white')
    expect(moves).not.toContain('e4')   // same-side blocking square
  })

  it('includes en passant square', () => {
    // White pawn on e5, black just moved d7-d5, ep square is d6
    const fen   = 'rnbqkbnr/ppp1pppp/8/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3'
    const board = parseFen(fen)
    const moves = pseudoLegalMoves(board, 'e5', 'white', 'd6')
    expect(moves).toContain('d6')   // en passant landing
  })

  it('black pawn on e7 can push to e6 and e5', () => {
    const board = parseFen(START_FEN)
    const moves = pseudoLegalMoves(board, 'e7', 'black')
    expect(moves).toContain('e6')
    expect(moves).toContain('e5')
  })

  it('black pawn does not double-push through blocking piece', () => {
    const fen   = '8/4p3/4P3/8/8/8/8/8 b - - 0 1'  // black pawn e7, white on e6
    const board = parseFen(fen)
    const moves = pseudoLegalMoves(board, 'e7', 'black')
    expect(moves).toHaveLength(0)
  })
})

// ── Knight ────────────────────────────────────────────────────────────────

describe('pseudoLegalMoves — Knight', () => {
  it('knight on g1 has two moves from start', () => {
    const board = parseFen(START_FEN)
    const moves = pseudoLegalMoves(board, 'g1', 'white')
    expect(moves).toContain('f3')
    expect(moves).toContain('h3')
    expect(moves).toHaveLength(2)
  })

  it('knight on e4 (empty board) has 8 moves', () => {
    const fen   = '8/8/8/8/4N3/8/8/8 w - - 0 1'
    const board = parseFen(fen)
    const moves = pseudoLegalMoves(board, 'e4', 'white')
    expect(moves).toHaveLength(8)
  })

  it('knight cannot jump to friendly-occupied squares', () => {
    // white knight on b1, white rooks on a3 and c3 (target squares for knight)
    const fen   = '8/8/R1R5/8/8/8/8/1N6 w - - 0 1'
    const board = parseFen(fen)
    const moves = pseudoLegalMoves(board, 'b1', 'white')
    expect(moves).not.toContain('a3')
    expect(moves).not.toContain('c3')
  })
})

// ── Bishop ────────────────────────────────────────────────────────────────

describe('pseudoLegalMoves — Bishop', () => {
  it('bishop on c1 is blocked by pawns at start', () => {
    const board = parseFen(START_FEN)
    expect(pseudoLegalMoves(board, 'c1', 'white')).toHaveLength(0)
  })

  it('bishop on d4 (empty board) reaches all diagonals', () => {
    const fen   = '8/8/8/8/3B4/8/8/8 w - - 0 1'
    const board = parseFen(fen)
    const moves = pseudoLegalMoves(board, 'd4', 'white')
    expect(moves.length).toBe(13)   // 3+3 + 3+4 diagonals
  })

  it('bishop is blocked by friendly piece on diagonal', () => {
    const fen   = '8/8/5B2/8/3B4/8/8/8 w - - 0 1'  // bishop on d4, friendly on f6
    const board = parseFen(fen)
    const moves = pseudoLegalMoves(board, 'd4', 'white')
    expect(moves).toContain('e5')
    expect(moves).not.toContain('f6')   // blocked by own piece
    expect(moves).not.toContain('g7')   // beyond block
  })

  it('bishop can capture enemy on diagonal', () => {
    const fen   = '8/8/5b2/8/3B4/8/8/8 w - - 0 1'  // d4 white, f6 black
    const board = parseFen(fen)
    const moves = pseudoLegalMoves(board, 'd4', 'white')
    expect(moves).toContain('f6')    // can capture
    expect(moves).not.toContain('g7')
  })
})

// ── Rook ──────────────────────────────────────────────────────────────────

describe('pseudoLegalMoves — Rook', () => {
  it('rook on a1 is blocked at start', () => {
    const board = parseFen(START_FEN)
    expect(pseudoLegalMoves(board, 'a1', 'white')).toHaveLength(0)
  })

  it('rook in the center (empty board) can reach 14 squares', () => {
    const fen   = '8/8/8/8/4R3/8/8/8 w - - 0 1'
    const board = parseFen(fen)
    expect(pseudoLegalMoves(board, 'e4', 'white')).toHaveLength(14)
  })
})

// ── Queen ─────────────────────────────────────────────────────────────────

describe('pseudoLegalMoves — Queen', () => {
  it('queen on d1 is blocked at start', () => {
    const board = parseFen(START_FEN)
    expect(pseudoLegalMoves(board, 'd1', 'white')).toHaveLength(0)
  })

  it('queen in center on empty board reaches 27 squares', () => {
    const fen   = '8/8/8/8/3Q4/8/8/8 w - - 0 1'
    const board = parseFen(fen)
    expect(pseudoLegalMoves(board, 'd4', 'white')).toHaveLength(27)
  })
})

// ── King ──────────────────────────────────────────────────────────────────

describe('pseudoLegalMoves — King', () => {
  it('king on e1 is blocked at start', () => {
    const board = parseFen(START_FEN)
    expect(pseudoLegalMoves(board, 'e1', 'white')).toHaveLength(0)
  })

  it('king in centre can move to 8 squares', () => {
    const fen   = '8/8/8/8/4K3/8/8/8 w - - 0 1'
    const board = parseFen(fen)
    expect(pseudoLegalMoves(board, 'e4', 'white')).toHaveLength(8)
  })

  it('includes king-side castling square g1 when path is clear', () => {
    // King on e1, rook on h1, f1 and g1 clear
    const fen   = '8/8/8/8/8/8/8/4K2R w K - 0 1'
    const board = parseFen(fen)
    const moves = pseudoLegalMoves(board, 'e1', 'white')
    expect(moves).toContain('g1')
  })

  it('does not include castling square when path is blocked', () => {
    const fen   = '8/8/8/8/8/8/8/4KN1R w K - 0 1'  // f1 is occupied by knight
    const board = parseFen(fen)
    const moves = pseudoLegalMoves(board, 'e1', 'white')
    expect(moves).not.toContain('g1')
  })

  it('includes queen-side castling square c8 for black when path clear', () => {
    const fen   = 'r3k3/8/8/8/8/8/8/8 b q - 0 1'
    const board = parseFen(fen)
    const moves = pseudoLegalMoves(board, 'e8', 'black')
    expect(moves).toContain('c8')
  })
})

// ── Edge cases ────────────────────────────────────────────────────────────

describe('pseudoLegalMoves — edge cases', () => {
  it('returns empty array for empty square', () => {
    const board = parseFen(START_FEN)
    expect(pseudoLegalMoves(board, 'e4', 'white')).toHaveLength(0)
  })

  it('returns empty array for square not on board', () => {
    const board = parseFen(START_FEN)
    expect(pseudoLegalMoves(board, 'z9', 'white')).toHaveLength(0)
  })
})
