/**
 * API Service — Repository Pattern.
 * Abstracts all HTTP communication with the Scala backend.
 * Components and the store never call fetch() directly.
 */

const BASE = import.meta.env.VITE_API_URL ?? ''   // empty → proxied by Vite dev server

class ApiError extends Error {
  constructor(message, status) {
    super(message)
    this.status = status
  }
}

async function request(path, options = {}) {
  const res = await fetch(BASE + path, {
    headers: { 'Content-Type': 'application/json' },
    ...options
  })
  if (res.ok) return res.json()
  const body = await res.json().catch(() => ({}))
  throw new ApiError(body.error ?? `HTTP ${res.status}`, res.status)
}

export const apiService = {
  /** GET /api/game/state */
  getState() {
    return request('/api/game/state')
  },

  /** POST /api/game/move  { move: "e2e4" } */
  makeMove(move) {
    return request('/api/game/move', {
      method: 'POST',
      body: JSON.stringify({ move })
    })
  },

  /** POST /api/game/reset */
  resetGame() {
    return request('/api/game/reset', {
      method: 'POST',
      body: '{}'
    })
  },

  /** POST /api/game/load-fen  { fen: "..." } */
  loadFen(fen) {
    return request('/api/game/load-fen', {
      method: 'POST',
      body: JSON.stringify({ fen })
    })
  },

  /** GET /api/game/fen  → { fen } */
  getFen() {
    return request('/api/game/fen')
  },

  /** GET /api/game/pgn  → { pgn } */
  getPgn() {
    return request('/api/game/pgn')
  }
}
