/**
 * SAN → Coordinate Notation Converter.
 *
 * Converts Standard Algebraic Notation (SAN) moves as found in PGN files
 * (e.g. "e4", "Nf3", "exd5", "O-O", "a8=Q") to the coordinate notation
 * expected by the backend (e.g. "e2e4", "g1f3", "e4d5", "e1g1", "a7a8Q").
 *
 * Uses pseudo-legal move generation to determine the source square.
 * Full legality is validated by the backend on every move submission.
 */

import { pseudoLegalMoves } from './moveGenerator.js'
import { parseFen, fenSide } from './fenUtils.js'

/**
 * Convert one SAN move to coordinate notation.
 *
 * @param {string} san  Move in SAN, e.g. "e4", "Nf3", "O-O", "exd5", "a8=Q"
 * @param {string} fen  Current-position FEN string
 * @returns {string|null}  Coordinate move ("e2e4") or null if conversion fails
 */
export function sanToCoordinate(san, fen) {
  if (!san || !fen) return null

  const board  = parseFen(fen)
  const side   = fenSide(fen)
  const fenEp  = fen.split(' ')[3]
  const epSq   = (fenEp && fenEp !== '-') ? fenEp : null

  // ── Castling ────────────────────────────────────────────────────────────
  // Accept both 'O' and '0' variants, with or without check/mate symbols
  const stripped = san.replace(/[+#!?]/g, '').trim()
  if (/^[Oo0]-[Oo0]-[Oo0]$/.test(stripped))
    return side === 'white' ? 'e1c1' : 'e8c8'
  if (/^[Oo0]-[Oo0]$/.test(stripped))
    return side === 'white' ? 'e1g1' : 'e8g8'

  let s = stripped

  // ── Promotion suffix ─────────────────────────────────────────────────────
  // Formats: "a8=Q", "axb8=Q", "e8Q" (no '=')
  let promo = ''
  const eqIdx = s.indexOf('=')
  if (eqIdx !== -1) {
    promo = s.slice(eqIdx + 1).toUpperCase()
    s     = s.slice(0, eqIdx)
  }

  // ── Route by first character ──────────────────────────────────────────────
  const first = s[0]
  if (first >= 'a' && first <= 'h') return convertPawn(s, promo, board, side, epSq)
  return convertPiece(s, promo, board, side, epSq)
}

// ─────────────────────────────────────────────────────────────────────────────

/**
 * Convert a pawn SAN move.
 * Examples: "e4", "e3", "exd5", "a8Q", "a8=Q" (promo already stripped into `promo`),
 *           "axb8" (capture-promotion, '=' stripped separately).
 */
function convertPawn(s, promo, board, side, epSq) {
  const clean = s.replace('x', '')  // remove capture marker

  // Inline promotion without '=': "e8Q"  (3 chars: file + rank + piece)
  let dest = clean
  if (clean.length === 3 && /[QRBN]$/i.test(clean)) {
    promo = promo || clean[2].toUpperCase()
    dest  = clean.slice(0, 2)
  } else {
    // "e4" → "e4", "ed5" (from "exd5") → last 2 chars = "d5"
    dest = clean.slice(-2)
  }

  const destFile = dest[0]
  const destRank = parseInt(dest[1], 10)
  const srcFile  = clean[0]              // file where the pawn comes from

  const pPiece = side === 'white' ? 'P' : 'p'
  const dir    = side === 'white' ? 1 : -1  // white moves up (+rank)

  let from = null

  if (srcFile === destFile) {
    // ── Non-capture push ──────────────────────────────────────────────────
    const r1 = destRank - dir
    if (r1 >= 1 && r1 <= 8 && board[srcFile + r1] === pPiece) {
      from = srcFile + r1
    } else {
      // Double push: pawn is 2 ranks back, middle square must be empty
      const r2   = destRank - dir * 2
      const rMid = destRank - dir
      if (r2 >= 1 && r2 <= 8 && board[srcFile + r2] === pPiece && !board[srcFile + rMid]) {
        from = srcFile + r2
      }
    }
  } else {
    // ── Diagonal capture ──────────────────────────────────────────────────
    // srcFile is given by SAN; source rank is 1 rank behind destination
    const srcRank = destRank - dir
    if (srcRank >= 1 && srcRank <= 8 && board[srcFile + srcRank] === pPiece) {
      from = srcFile + srcRank
    }
  }

  if (!from) return null
  return from + dest + (promo || '')
}

/**
 * Convert a piece SAN move (N, B, R, Q, K).
 * Examples: "Nf3", "Nbd7", "R1e1", "Qxe4", "Kg1"
 */
function convertPiece(s, promo, board, side, epSq) {
  const clean     = s.replace('x', '')
  const pieceChar = clean[0]                // 'N','B','R','Q','K'
  const piece     = side === 'white' ? pieceChar : pieceChar.toLowerCase()
  const dest      = clean.slice(-2)         // last 2 chars are destination
  const disambig  = clean.slice(1, -2)      // optional: file, rank, or full square

  // Collect all squares that carry this piece type
  const candidates = Object.entries(board)
    .filter(([, p]) => p === piece)
    .map(([sq]) => sq)

  // Keep only those whose pseudo-legal moves include dest
  const reachable = candidates.filter(src =>
    pseudoLegalMoves(board, src, side, epSq).includes(dest)
  )

  // Apply SAN disambiguation (file = single letter, rank = single digit, or full square)
  let filtered = reachable
  if (disambig) {
    filtered = reachable.filter(sq =>
      sq[0] === disambig ||   // file: "d"
      sq[1] === disambig ||   // rank: "3"
      sq    === disambig      // full square: "d3"
    )
  }

  if (filtered.length === 0) return null
  // If still multiple candidates (unusual), take the first — backend validates
  return filtered[0] + dest + (promo || '')
}
