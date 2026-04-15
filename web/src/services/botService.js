/**
 * Bot Service — Repository Pattern.
 * All HTTP communication with the Python bot microservice.
 * Components never call fetch() directly.
 */

const BASE = import.meta.env.VITE_BOT_URL ?? '/bot-api'

class BotError extends Error {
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
  throw new BotError(body.detail ?? `HTTP ${res.status}`, res.status)
}

export const botService = {
  /** GET /bots → [{ id, name, avatar, description, difficulty }] */
  listBots() {
    return request('/bots')
  },

  /** GET /bots/:id → { id, name, avatar, description, difficulty } */
  getBot(id) {
    return request(`/bots/${id}`)
  },

  /** POST /bots/:id/move  { fen } → { move: "e7e5" } */
  requestMove(id, fen) {
    return request(`/bots/${id}/move`, {
      method: 'POST',
      body: JSON.stringify({ fen })
    })
  },

  /**
   * POST /bots/:id/taunt  { fen, event } → { message: "..." }
   * Events: game_start | my_move | opponent_blunder | check_given |
   *         in_check | winning | losing | checkmate_win | stalemate
   */
  requestTaunt(id, fen, event) {
    return request(`/bots/${id}/taunt`, {
      method: 'POST',
      body: JSON.stringify({ fen, event })
    })
  },

  /** POST /bots/:id/reset — clear message history for a fresh game */
  resetBot(id) {
    return request(`/bots/${id}/reset`, { method: 'POST' })
  },

  /** GET /health → { status: "ok" } */
  health() {
    return request('/health')
  }
}
