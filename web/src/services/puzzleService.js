const BASE = import.meta.env.VITE_PUZZLE_URL ?? '/puzzle-api'

async function request(path, options = {}) {
  const res = await fetch(BASE + path, {
    headers: { 'Content-Type': 'application/json' },
    ...options
  })
  if (res.ok) return res.json()
  const body = await res.json().catch(() => ({}))
  throw new Error(body.detail ?? `HTTP ${res.status}`)
}

export const puzzleService = {
  getRandom({ theme, minRating, maxRating } = {}) {
    const p = new URLSearchParams()
    if (theme)     p.set('theme', theme)
    if (minRating) p.set('minRating', minRating)
    if (maxRating) p.set('maxRating', maxRating)
    const qs = p.toString() ? `?${p}` : ''
    return request(`/puzzles/random${qs}`)
  },
  getDaily()      { return request('/puzzles/daily') },
  getThemes()     { return request('/puzzles/themes') },
  getById(id)     { return request(`/puzzles/${id}`) },
  solve(id, moves) {
    return request(`/puzzles/${id}/solve`, {
      method: 'POST',
      body: JSON.stringify({ moves })
    })
  },
  health() { return request('/health') }
}
