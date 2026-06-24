/**
 * API Service — Repository Pattern.
 * Abstracts all HTTP communication with the Scala backend.
 * Components and the store never call fetch() directly.
 */

import keycloak from './keycloak.js'

const BASE = import.meta.env.VITE_API_URL ?? ''   // empty → proxied by Vite dev server

class ApiError extends Error {
  constructor(message, status) {
    super(message)
    this.status = status
  }
}

async function request(path, options = {}) {
  const res = await fetch(BASE + path, {
    headers: {
      'Content-Type': 'application/json',
      ...(keycloak.token ? { Authorization: `Bearer ${keycloak.token}` } : {})
    },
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
  },

  /** POST /api/games  → saves current game as a new record */
  saveGame(fen, moves, status, pgn = '') {
    return request('/api/games', {
      method: 'POST',
      body: JSON.stringify({ fen, moves, status, pgn })
    })
  },

  /** PUT /api/games/:id  → update existing record */
  updateGame(id, fen, moves, status, pgn = '') {
    return request(`/api/games/${id}`, {
      method: 'PUT',
      body: JSON.stringify({ fen, moves, status, pgn })
    })
  },

  /** GET /api/games  → list all saved records */
  listGames() {
    return request('/api/games')
  },

  /** DELETE /api/games/:id */
  deleteGame(id) {
    return fetch((import.meta.env.VITE_API_URL ?? '') + `/api/games/${id}`, {
      method: 'DELETE',
      headers: { 'Content-Type': 'application/json' }
    }).then(res => res.ok)
  }
}
