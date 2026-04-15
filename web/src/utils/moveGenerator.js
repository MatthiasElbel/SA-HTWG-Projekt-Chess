/**
 * Pseudo-legal move generator.
 *
 * Computes squares a piece can physically reach according to its movement rules,
 * WITHOUT checking whether the king ends up in check.  Full legality is
 * validated by the Scala backend on every move submission.
 *
 * Used for:
 *   1. Board UI — show available-move hints when a piece is selected.
 *   2. SAN converter — find the source square for SAN moves during PGN import.
 */

const FILES = 'abcdefgh'

function fileIdx(sq) { return FILES.indexOf(sq[0]) }
function rankIdx(sq) { return parseInt(sq[1], 10) - 1 }

function makeSquare(f, r) {
  if (f < 0 || f > 7 || r < 0 || r > 7) return null
  return FILES[f] + (r + 1)
}

function isWhitePiece(p) { return p >= 'A' && p <= 'Z' }

// Sliding directions per piece type
const SLIDE_DIRS = {
  B: [[-1,-1],[-1, 1],[ 1,-1],[ 1, 1]],
  R: [[-1, 0],[ 1, 0],[ 0,-1],[ 0, 1]],
  Q: [[-1,-1],[-1, 0],[-1, 1],[ 0,-1],[ 0, 1],[ 1,-1],[ 1, 0],[ 1, 1]]
}

/**
 * Return all pseudo-legal destination squares for the piece on `from`.
 *
 * @param {Record<string,string>} board   Square → piece map (from parseFen)
 * @param {string}  from                  Source square, e.g. "e2"
 * @param {'white'|'black'} side          Side to move
 * @param {string|null} [epSquare]        En-passant target square from FEN ("-" → null)
 * @returns {string[]}
 */
export function pseudoLegalMoves(board, from, side, epSquare = null) {
  const piece = board[from]
  if (!piece) return []

  const pType = piece.toUpperCase()
  const f = fileIdx(from)
  const r = rankIdx(from)
  const moves = []

  const isFriendly = sq => {
    const p = board[sq]
    return !!p && (side === 'white' ? isWhitePiece(p) : !isWhitePiece(p))
  }

  // Add square if it exists and is not occupied by a friendly piece
  const push = sq => { if (sq && !isFriendly(sq)) moves.push(sq) }

  // Slide along a direction until blocked
  const slide = dirs => {
    for (const [df, dr] of dirs) {
      let cf = f + df, cr = r + dr
      while (cf >= 0 && cf <= 7 && cr >= 0 && cr <= 7) {
        const sq = makeSquare(cf, cr)
        if (board[sq]) { push(sq); break }   // blocked — add only if enemy
        moves.push(sq)
        cf += df; cr += dr
      }
    }
  }

  switch (pType) {

    case 'P': {
      const dir     = side === 'white' ? 1 : -1    // rank direction: white moves up
      const startR  = side === 'white' ? 1 : 6     // rank index of starting rank

      // Forward 1
      const fwd1 = makeSquare(f, r + dir)
      if (fwd1 && !board[fwd1]) {
        moves.push(fwd1)
        // Forward 2 from starting rank if path is clear
        if (r === startR) {
          const fwd2 = makeSquare(f, r + dir * 2)
          if (fwd2 && !board[fwd2]) moves.push(fwd2)
        }
      }
      // Diagonal captures (regular + en passant)
      for (const df of [-1, 1]) {
        const capSq = makeSquare(f + df, r + dir)
        if (!capSq) continue
        const target = board[capSq]
        if (target) {
          // Capture only enemy pieces
          if (isWhitePiece(target) !== (side === 'white')) moves.push(capSq)
        }
        if (capSq === epSquare) moves.push(capSq)   // en passant landing square
      }
      break
    }

    case 'N': {
      for (const [df, dr] of [[-2,-1],[-2,1],[-1,-2],[-1,2],[1,-2],[1,2],[2,-1],[2,1]])
        push(makeSquare(f + df, r + dr))
      break
    }

    case 'B': case 'R': case 'Q':
      slide(SLIDE_DIRS[pType])
      break

    case 'K': {
      for (const [df, dr] of [[-1,-1],[-1,0],[-1,1],[0,-1],[0,1],[1,-1],[1,0],[1,1]])
        push(makeSquare(f + df, r + dr))

      // Castling — simplified: backend validates rights & check conditions
      if (from === 'e1' && side === 'white') {
        if (!board['f1'] && !board['g1'])                    moves.push('g1')  // O-O
        if (!board['d1'] && !board['c1'] && !board['b1'])    moves.push('c1')  // O-O-O
      }
      if (from === 'e8' && side === 'black') {
        if (!board['f8'] && !board['g8'])                    moves.push('g8')  // O-O
        if (!board['d8'] && !board['c8'] && !board['b8'])    moves.push('c8')  // O-O-O
      }
      break
    }
  }

  return moves.filter(Boolean)
}
