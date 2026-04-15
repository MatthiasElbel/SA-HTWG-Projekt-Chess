const BASE = import.meta.env.VITE_OPENINGS_URL ?? '/openings-api'

async function request(path, options = {}) {
  const res = await fetch(BASE + path, {
    headers: { 'Content-Type': 'application/json' },
    ...options
  })
  if (res.ok) return res.json()
  if (res.status === 404) return null
  throw new Error(`HTTP ${res.status}`)
}

export const openingsService = {
  /** Look up opening by UCI move sequence e.g. ['e2e4','c7c5'] */
  byMoves(moves) {
    const q = moves.join('+')
    return request(`/openings?moves=${encodeURIComponent(q)}`)
  },
  byFen(fen)   { return request(`/openings?fen=${encodeURIComponent(fen)}`) },
  search(q)    { return request(`/openings/search?q=${encodeURIComponent(q)}`) },
  byEco(code)  { return request(`/openings/eco/${code}`) },
  tree(fen)    { return request(`/openings/tree?fen=${encodeURIComponent(fen)}`) },
  health()     { return request('/health') }
}
