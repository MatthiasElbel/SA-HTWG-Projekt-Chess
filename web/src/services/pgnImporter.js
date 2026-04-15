/**
 * PGN Importer — Strategy Pattern.
 * Parses PGN text and extracts an ordered list of move tokens.
 *
 * Supported input:
 *   - PGN with or without headers ([Key "Value"] lines)
 *   - Brace comments  { … }
 *   - Semicolon comments  ; to end of line
 *   - Move number tokens  1.  2.  1...  etc.
 *   - NAG annotation glyphs  $1  $18  etc.
 *   - Result tokens  1-0  0-1  1/2-1/2  *
 *
 * The backend parser accepts moves in coordinate notation (e2e4, Nf3, a7a8Q).
 * When importing standard PGN (SAN like "e4"), moves are passed as-is and
 * the backend will accept what it can validate; unsupported SAN triggers an
 * error that surfaces to the user.
 */

const RESULT_RE   = /^(1-0|0-1|1\/2-1\/2|\*)$/
const MOVE_NUM_RE = /^\d+\.+$/
const NAG_RE      = /^\$\d+$/

/**
 * Extract move tokens from a PGN string.
 * @param {string} pgn
 * @returns {{ moves: string[], headers: Record<string,string>, error: string|null }}
 */
export function extractMovesFromPgn(pgn) {
  if (!pgn || typeof pgn !== 'string') {
    return { moves: [], headers: {}, error: 'Empty input' }
  }

  // ── 1. Parse headers ──────────────────────────────────────────────────
  const headers = {}
  const headerRe = /^\[(\w+)\s+"([^"]*)"\]/gm
  let m
  while ((m = headerRe.exec(pgn)) !== null) {
    headers[m[1]] = m[2]
  }

  // ── 2. Strip headers ──────────────────────────────────────────────────
  let text = pgn.replace(/^\[.*\]$/gm, '')

  // ── 3. Strip brace comments  { … } ────────────────────────────────────
  text = text.replace(/\{[^}]*\}/g, ' ')

  // ── 4. Strip semicolon comments ───────────────────────────────────────
  text = text.replace(/;[^\n]*/g, ' ')

  // ── 5. Remove variation parentheses (simple, non-nested) ──────────────
  // Full nested support would need a real parser; we flatten one level.
  text = text.replace(/\([^()]*\)/g, ' ')

  // ── 6. Tokenise ───────────────────────────────────────────────────────
  const tokens = text.trim().split(/\s+/).filter(Boolean)

  const moves = []
  for (const tok of tokens) {
    if (MOVE_NUM_RE.test(tok)) continue   // 1.  2...
    if (RESULT_RE.test(tok))   continue   // 1-0  *
    if (NAG_RE.test(tok))      continue   // $1
    moves.push(tok)
  }

  return { moves, headers, error: moves.length === 0 ? 'No moves found in PGN' : null }
}

/**
 * Build a minimal PGN string from a history array and optional metadata.
 * Used client-side for live display; the backend produces the canonical export.
 */
export function buildPgnString(history, { white = '?', black = '?', result = '*', event = '?' } = {}) {
  const date = new Date().toISOString().slice(0, 10).replace(/-/g, '.')
  const headerBlock = [
    `[Event "${event}"]`,
    `[Date "${date}"]`,
    `[White "${white}"]`,
    `[Black "${black}"]`,
    `[Result "${result}"]`
  ].join('\n')

  const moveText = history.reduce((acc, mv, i) => {
    if (i % 2 === 0) acc += `${Math.floor(i / 2) + 1}. `
    acc += mv
    acc += i < history.length - 1 ? ' ' : ''
    return acc
  }, '')

  return headerBlock + '\n\n' + moveText + (moveText ? ' ' + result : result)
}
