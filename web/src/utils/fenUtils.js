/**
 * FEN utilities — pure functions, no side effects.
 * Strategy Pattern: fenUtils and pgnImporter are interchangeable import strategies.
 */

export const FILES = 'abcdefgh'

export const PIECE_UNICODE = {
  K: '♔', Q: '♕', R: '♖', B: '♗', N: '♘', P: '♙',
  k: '♚', q: '♛', r: '♜', b: '♝', n: '♞', p: '♟'
}

export const PIECE_VALUES = { P: 1, N: 3, B: 3, R: 5, Q: 9, p: 1, n: 3, b: 3, r: 5, q: 9 }

const INIT_COUNTS = { P: 8, N: 2, B: 2, R: 2, Q: 1, K: 1, p: 8, n: 2, b: 2, r: 2, q: 1, k: 1 }

/**
 * Parse FEN position into a square → piece map.
 * e.g. { e1: 'K', e8: 'k', ... }
 */
export function parseFen(fen) {
  const board = {}
  const position = fen.split(' ')[0]
  position.split('/').forEach((row, rankIdx) => {
    let fileIdx = 0
    for (const ch of row) {
      if (/\d/.test(ch)) {
        fileIdx += parseInt(ch, 10)
      } else {
        board[FILES[fileIdx] + (8 - rankIdx)] = ch
        fileIdx++
      }
    }
  })
  return board
}

/** 'white' | 'black' from FEN active colour field */
export function fenSide(fen) {
  return fen.split(' ')[1] === 'w' ? 'white' : 'black'
}

/** True for uppercase (white) pieces */
export function isWhitePiece(piece) {
  return piece >= 'A' && piece <= 'Z'
}

/**
 * Compute captured pieces and material balance from a FEN.
 * Returns:
 *   whiteCaptured  — glyphs of black pieces white has captured
 *   blackCaptured  — glyphs of white pieces black has captured
 *   materialDiff   — positive = white ahead, negative = black ahead
 */
export function computeCaptured(fen) {
  const curr = {}
  for (const ch of fen.split(' ')[0]) {
    if (/[PNBRQKpnbrqk]/.test(ch)) curr[ch] = (curr[ch] || 0) + 1
  }

  const whiteCaptured = []  // white captured these (black pieces gone)
  const blackCaptured = []  // black captured these (white pieces gone)
  let whiteMaterial = 0
  let blackMaterial = 0

  for (const [pc, initCount] of Object.entries(INIT_COUNTS)) {
    const gone = initCount - (curr[pc] || 0)
    if (gone <= 0) continue
    const glyph = PIECE_UNICODE[pc]
    const val   = PIECE_VALUES[pc] || 0
    if (isWhitePiece(pc)) {
      // White piece was captured → black captured it
      blackCaptured.push(...Array(gone).fill(glyph))
      blackMaterial += val * gone
    } else {
      // Black piece was captured → white captured it
      whiteCaptured.push(...Array(gone).fill(glyph))
      whiteMaterial += val * gone
    }
  }

  return {
    whiteCaptured,
    blackCaptured,
    materialDiff: whiteMaterial - blackMaterial   // >0 white ahead
  }
}

/** Find the square of a given piece character (first occurrence) */
export function findPiece(board, piece) {
  return Object.keys(board).find(sq => board[sq] === piece) ?? null
}

/** True when square colour is light */
export function isLightSquare(squareName) {
  const f = FILES.indexOf(squareName[0])
  const r = parseInt(squareName[1], 10) - 1
  return (f + r) % 2 !== 0
}

/**
 * Build ordered array of square names for rendering.
 * @param {boolean} flipped  true = black's perspective (rank 1 at top, file h at left)
 */
export function boardSquares(flipped) {
  const squares = []
  if (flipped) {
    for (let r = 1; r <= 8; r++)
      for (let f = 7; f >= 0; f--)
        squares.push(FILES[f] + r)
  } else {
    for (let r = 8; r >= 1; r--)
      for (let f = 0; f < 8; f++)
        squares.push(FILES[f] + r)
  }
  return squares
}

/** Should the file label be shown on this square? (bottom row) */
export function showFileLabel(sq, flipped) {
  const rank = parseInt(sq[1], 10)
  return flipped ? rank === 8 : rank === 1
}

/** Should the rank label be shown on this square? (left column) */
export function showRankLabel(sq, flipped) {
  const file = sq[0]
  return flipped ? file === 'h' : file === 'a'
}
