<template>
  <div class="tournament-page">

    <header class="t-header">
      <RouterLink to="/" class="back-link">‹ Zurück zum Spiel</RouterLink>
      <h1 class="t-title">🏆 Turnierserver</h1>
      <p class="t-subtitle">Bot-Registrierung &amp; autonome Turnierteilnahme</p>
    </header>

    <!-- ── Bot-Identität ──────────────────────────────────────────────── -->
    <section class="t-section">
      <h2 class="t-section-title">Bot-Identität</h2>

      <div v-if="!token" class="register-box">
        <p class="t-hint">Registriere deinen Bot beim Turnierserver, um ein JWT-Token zu erhalten.</p>
        <div class="input-row">
          <input v-model="botName" class="t-input" placeholder="Bot-Name (z.B. ChessBot42)" maxlength="32" />
          <button class="t-btn t-btn-primary" :disabled="registering || !botName.trim()" @click="registerBot">
            {{ registering ? 'Registriere…' : 'Registrieren' }}
          </button>
        </div>
        <p v-if="registerError" class="t-error">{{ registerError }}</p>
      </div>

      <div v-else class="identity-box">
        <div class="id-row">
          <span class="id-label">Name</span>
          <span class="id-val">{{ botName }}</span>
        </div>
        <div class="id-row">
          <span class="id-label">Bot-ID</span>
          <code class="id-code">{{ botId }}</code>
        </div>
        <div class="id-row">
          <span class="id-label">Token</span>
          <code class="id-code token-preview">{{ token.slice(0, 40) }}…</code>
        </div>
        <button class="t-btn t-btn-ghost" @click="logout">Abmelden</button>
      </div>
    </section>

    <!-- ── Difficulty ─────────────────────────────────────────────────── -->
    <section class="t-section" v-if="token">
      <h2 class="t-section-title">Schwierigkeitsgrad</h2>
      <div class="difficulty-row">
        <button
          v-for="d in difficulties"
          :key="d.id"
          class="diff-btn"
          :class="{ active: difficulty === d.id }"
          @click="difficulty = d.id"
        >
          <span class="diff-icon">{{ d.icon }}</span>
          <span class="diff-name">{{ d.name }}</span>
          <span class="diff-desc">{{ d.desc }}</span>
        </button>
      </div>
    </section>

    <!-- ── Turniere ───────────────────────────────────────────────────── -->
    <section class="t-section" v-if="token">
      <div class="section-head">
        <h2 class="t-section-title">Verfügbare Turniere</h2>
        <button class="t-btn t-btn-ghost icon-btn" @click="loadTournaments" :disabled="loadingTournaments">
          {{ loadingTournaments ? '…' : '↺' }}
        </button>
      </div>

      <p v-if="tourError" class="t-error">{{ tourError }}</p>
      <p v-if="!loadingTournaments && allTournaments.length === 0" class="t-hint">
        Keine Turniere gefunden. Lade die Liste neu oder erstelle eines auf dem Turnierserver.
      </p>

      <div class="tour-grid">
        <div
          v-for="t in allTournaments"
          :key="t.id"
          class="tour-card"
          :class="'status-' + t.status"
        >
          <div class="tour-card-head">
            <span class="tour-name">{{ t.fullName }}</span>
            <span class="tour-badge" :class="'badge-' + t.status">{{ t.status }}</span>
          </div>
          <div class="tour-meta">
            <span>Format: <b>{{ t.format }}</b></span>
            <span>Runden: <b>{{ t.nbRounds }}</b></span>
            <span>Spieler: <b>{{ t.nbPlayers }}</b></span>
            <span>Zeit: <b>{{ t.clock?.limit }}s +{{ t.clock?.increment }}s</b></span>
          </div>

          <div class="tour-actions">
            <template v-if="t.status === 'created'">
              <button
                v-if="!isActive(t.id)"
                class="t-btn t-btn-primary"
                :disabled="joining === t.id"
                @click="joinTournament(t.id)"
              >
                {{ joining === t.id ? 'Beitreten…' : 'Beitreten' }}
              </button>
              <button
                v-else
                class="t-btn t-btn-danger"
                :disabled="leaving === t.id"
                @click="leaveTournament(t.id)"
              >
                {{ leaving === t.id ? 'Verlasse…' : 'Verlassen' }}
              </button>
            </template>
            <template v-else-if="t.status === 'started' && isActive(t.id)">
              <span class="playing-badge">● Spiele gerade</span>
            </template>
            <template v-else-if="t.status === 'finished'">
              <button class="t-btn t-btn-ghost" @click="showResults(t.id)">Ergebnisse</button>
            </template>
          </div>
        </div>
      </div>
    </section>

    <!-- ── Aktive Teilnahmen ──────────────────────────────────────────── -->
    <section class="t-section" v-if="token && active.length > 0">
      <h2 class="t-section-title">Aktive Teilnahmen</h2>
      <div class="active-list">
        <div v-for="a in active" :key="a.tournament_id" class="active-card">

          <!-- Tournament header row -->
          <div class="active-header">
            <code class="active-id">{{ a.tournament_id }}</code>
            <span class="active-status" :class="'astatus-' + a.status">{{ a.status }}</span>
            <span class="active-diff">{{ a.difficulty }}</span>
          </div>

          <!-- Live game boards -->
          <div class="games-row" v-if="Object.keys(a.game_states).length > 0">
            <div
              v-for="[gid, gs] in Object.entries(a.game_states)"
              :key="gid"
              class="game-block"
            >
              <!-- Game info bar -->
              <div class="game-info-bar">
                <span class="gid-label">{{ gid.slice(0, 8) }}</span>
                <span class="color-badge" :class="'cbadge-' + gs.color">
                  {{ gs.color === 'white' ? '♙ Weiß' : '♟ Schwarz' }}
                </span>
                <span class="turn-badge" :class="gs.turn === gs.color ? 'turn-mine' : 'turn-opp'">
                  {{ gs.status === 'finished' ? 'Beendet' : gs.turn === gs.color ? '▶ Mein Zug' : '⏳ Gegner' }}
                </span>
              </div>

              <!-- Mini chess board -->
              <div class="mini-board" v-if="gs.fen">
                <div
                  v-for="(row, ri) in fenToBoard(gs.fen, gs.color)"
                  :key="ri"
                  class="board-row"
                >
                  <div
                    v-for="(piece, ci) in row"
                    :key="ci"
                    class="board-cell"
                    :class="(ri + ci) % 2 === 0 ? 'cell-light' : 'cell-dark'"
                  >
                    <span
                      v-if="piece"
                      class="piece"
                      :class="piece === piece.toUpperCase() ? 'piece-white' : 'piece-black'"
                    >{{ PIECES[piece] }}</span>
                  </div>
                </div>
              </div>
              <div class="mini-board board-waiting" v-else>
                Warte auf<br>Spielstart…
              </div>
            </div>
          </div>

          <!-- No games yet -->
          <p v-else class="t-hint" style="margin:8px 0 0">Warte auf erste Partie…</p>
        </div>
      </div>
    </section>

    <!-- ── Ergebnis-Modal ─────────────────────────────────────────────── -->
    <div v-if="resultsModal" class="modal-overlay" @click.self="resultsModal = null">
      <div class="modal">
        <div class="modal-head">
          <h3>Turnierergebnisse</h3>
          <button class="modal-close" @click="resultsModal = null">✕</button>
        </div>
        <div v-if="resultsModal.loading" class="t-hint">Lade Ergebnisse…</div>
        <table v-else class="results-table">
          <thead>
            <tr><th>#</th><th>Bot</th><th>Punkte</th><th>S</th><th>U</th><th>N</th></tr>
          </thead>
          <tbody>
            <tr v-for="r in resultsModal.rows" :key="r.rank">
              <td>{{ r.rank }}</td>
              <td>{{ r.bot?.name }}</td>
              <td>{{ r.points }}</td>
              <td>{{ r.wins }}</td>
              <td>{{ r.draws }}</td>
              <td>{{ r.losses }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

  </div>
</template>

<script setup>
import { ref, onMounted, onUnmounted } from 'vue'

const BOT_API = '/bot-api'
const STORAGE_KEY = 'nowchess_identity'

// ── Identity state ─────────────────────────────────────────────────────
const botName    = ref('')
const botId      = ref('')
const token      = ref('')
const registering = ref(false)
const registerError = ref('')

function loadIdentity() {
  try {
    const stored = JSON.parse(localStorage.getItem(STORAGE_KEY) || 'null')
    if (stored?.token) {
      botName.value = stored.name
      botId.value   = stored.id
      token.value   = stored.token
    }
  } catch (_) { /* ignore */ }
}

function saveIdentity() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify({
    name: botName.value, id: botId.value, token: token.value
  }))
}

function logout() {
  localStorage.removeItem(STORAGE_KEY)
  botName.value = ''; botId.value = ''; token.value = ''
}

async function registerBot() {
  registerError.value = ''
  registering.value = true
  try {
    const res = await fetch(`${BOT_API}/tournament/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ name: botName.value.trim(), is_bot: true }),
    })
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const data = await res.json()
    botId.value   = data.id
    token.value   = data.token
    saveIdentity()
    await loadTournaments()
  } catch (e) {
    registerError.value = `Registrierung fehlgeschlagen: ${e.message}`
  } finally {
    registering.value = false
  }
}

// ── Difficulty ──────────────────────────────────────────────────────────
const difficulty = ref('medium')
const difficulties = [
  { id: 'easy',     icon: '🐣', name: 'Leicht',    desc: 'Tiefe 1 + Zufall' },
  { id: 'medium',   icon: '⚔️', name: 'Mittel',   desc: 'Tiefe 3' },
  { id: 'hard',     icon: '🦅', name: 'Schwer',    desc: 'Tiefe 4' },
  { id: 'advanced', icon: '🧠', name: 'Profi',     desc: 'Tiefe 5' },
]

// ── Tournament list ─────────────────────────────────────────────────────
const allTournaments    = ref([])
const loadingTournaments = ref(false)
const tourError         = ref('')
const joining           = ref('')
const leaving           = ref('')

async function loadTournaments() {
  loadingTournaments.value = true
  tourError.value = ''
  try {
    const res = await fetch(`${BOT_API}/tournament`)
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const data = await res.json()
    const created  = (data.created  || []).map(t => ({ ...t, status: 'created' }))
    const started  = (data.started  || []).map(t => ({ ...t, status: 'started' }))
    const finished = (data.finished || []).map(t => ({ ...t, status: 'finished' }))
    allTournaments.value = [...started, ...created, ...finished]
  } catch (e) {
    tourError.value = `Turniere konnten nicht geladen werden: ${e.message}`
  } finally {
    loadingTournaments.value = false
  }
}

// ── Active participations ───────────────────────────────────────────────
const active = ref([])

async function loadActive() {
  try {
    const res = await fetch(`${BOT_API}/tournament/active`)
    if (res.ok) active.value = await res.json()
  } catch (_) { /* best-effort */ }
}

function isActive(id) {
  return active.value.some(a => a.tournament_id === id)
}

async function joinTournament(id) {
  joining.value = id
  try {
    const res = await fetch(`${BOT_API}/tournament/${id}/join`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ bot_id: 'minimax', token: token.value, difficulty: difficulty.value }),
    })
    if (!res.ok) {
      const err = await res.json().catch(() => ({}))
      throw new Error(err.detail || `HTTP ${res.status}`)
    }
    await loadActive()
  } catch (e) {
    tourError.value = `Beitreten fehlgeschlagen: ${e.message}`
  } finally {
    joining.value = ''
  }
}

async function leaveTournament(id) {
  leaving.value = id
  try {
    await fetch(`${BOT_API}/tournament/${id}/leave`, { method: 'DELETE' })
    await loadActive()
  } catch (_) { /* ignore */ }
  finally { leaving.value = '' }
}

// ── Results modal ───────────────────────────────────────────────────────
const resultsModal = ref(null)

async function showResults(id) {
  resultsModal.value = { loading: true, rows: [] }
  try {
    const res = await fetch(`${BOT_API}/tournament/${id}/results`)
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    resultsModal.value = { loading: false, rows: await res.json() }
  } catch (e) {
    resultsModal.value = { loading: false, rows: [], error: e.message }
  }
}

// ── Chess board rendering ───────────────────────────────────────────────
const PIECES = {
  K: '♔', Q: '♕', R: '♖', B: '♗', N: '♘', P: '♙',
  k: '♚', q: '♛', r: '♜', b: '♝', n: '♞', p: '♟',
}

function fenToBoard(fen, botColor) {
  const ranks = fen.split(' ')[0].split('/')
  const board = ranks.map(rank => {
    const cells = []
    for (const ch of rank) {
      if (/\d/.test(ch)) for (let i = 0; i < +ch; i++) cells.push(null)
      else cells.push(ch)
    }
    return cells
  })
  // Flip board when bot plays as black so bot's pieces are at bottom
  if (botColor === 'black') {
    return board.slice().reverse().map(r => r.slice().reverse())
  }
  return board
}

// ── Lifecycle ───────────────────────────────────────────────────────────
let pollTimer = null

onMounted(async () => {
  loadIdentity()
  if (token.value) {
    await Promise.all([loadTournaments(), loadActive()])
  }
  pollTimer = setInterval(loadActive, 2000)
})

onUnmounted(() => clearInterval(pollTimer))
</script>

<style scoped>
.tournament-page {
  min-height: 100vh;
  background: #1a1a2e;
  color: #e0d6c8;
  font-family: 'Segoe UI', sans-serif;
  padding: 0 0 60px;
}

/* ── Header ─────────────────────────────────────────────────────────── */
.t-header {
  background: linear-gradient(135deg, #0f3460, #16213e);
  padding: 28px 32px 24px;
  border-bottom: 1px solid #2a2a4a;
}
.back-link {
  display: inline-block;
  color: #a0b4d0;
  text-decoration: none;
  font-size: 14px;
  margin-bottom: 12px;
}
.back-link:hover { color: #e0d6c8; }
.t-title { margin: 0 0 6px; font-size: 28px; font-weight: 700; }
.t-subtitle { margin: 0; color: #8090a8; font-size: 14px; }

/* ── Sections ────────────────────────────────────────────────────────── */
.t-section {
  max-width: 900px;
  margin: 32px auto 0;
  padding: 0 24px;
}
.t-section-title {
  font-size: 17px;
  font-weight: 600;
  color: #c0d4f0;
  margin: 0 0 16px;
  border-bottom: 1px solid #2a3050;
  padding-bottom: 8px;
}
.section-head {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}
.section-head .t-section-title { margin: 0; border: none; padding: 0; }

/* ── Buttons ────────────────────────────────────────────────────────── */
.t-btn {
  padding: 8px 18px;
  border-radius: 6px;
  border: none;
  cursor: pointer;
  font-size: 14px;
  font-weight: 600;
  transition: opacity 0.15s;
}
.t-btn:disabled { opacity: 0.45; cursor: not-allowed; }
.t-btn-primary  { background: #4a90e2; color: #fff; }
.t-btn-primary:not(:disabled):hover { background: #5aa0f2; }
.t-btn-ghost    { background: transparent; color: #a0b4d0; border: 1px solid #3a4060; }
.t-btn-ghost:not(:disabled):hover { border-color: #6080a0; color: #e0d6c8; }
.t-btn-danger   { background: #c0392b; color: #fff; }
.t-btn-danger:not(:disabled):hover { background: #e74c3c; }
.icon-btn { padding: 6px 12px; font-size: 16px; }

/* ── Register / Identity ────────────────────────────────────────────── */
.register-box, .identity-box {
  background: #16213e;
  border: 1px solid #2a3050;
  border-radius: 10px;
  padding: 20px 24px;
}
.t-hint { color: #8090a8; font-size: 13px; margin: 0 0 14px; }
.input-row { display: flex; gap: 10px; align-items: center; }
.t-input {
  flex: 1;
  background: #0f1a30;
  border: 1px solid #3a4060;
  color: #e0d6c8;
  border-radius: 6px;
  padding: 8px 12px;
  font-size: 14px;
  outline: none;
}
.t-input:focus { border-color: #4a90e2; }
.t-error { color: #e74c3c; font-size: 13px; margin: 10px 0 0; }

.id-row { display: flex; gap: 12px; align-items: center; margin-bottom: 8px; }
.id-label { width: 70px; font-size: 12px; color: #6080a0; text-transform: uppercase; }
.id-val { font-size: 15px; font-weight: 600; }
.id-code { font-family: monospace; font-size: 13px; color: #80c0ff; background: #0a1220; padding: 2px 6px; border-radius: 4px; }
.token-preview { max-width: 340px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; display: inline-block; vertical-align: middle; }

/* ── Difficulty ──────────────────────────────────────────────────────── */
.difficulty-row { display: flex; gap: 12px; flex-wrap: wrap; }
.diff-btn {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  background: #16213e;
  border: 2px solid #2a3050;
  border-radius: 10px;
  padding: 14px 20px;
  cursor: pointer;
  transition: border-color 0.15s;
  color: #e0d6c8;
  min-width: 90px;
}
.diff-btn:hover { border-color: #4a90e2; }
.diff-btn.active { border-color: #4a90e2; background: #1a3060; }
.diff-icon { font-size: 22px; }
.diff-name { font-size: 13px; font-weight: 700; }
.diff-desc { font-size: 11px; color: #6080a0; }

/* ── Tournament cards ────────────────────────────────────────────────── */
.tour-grid { display: flex; flex-direction: column; gap: 12px; }
.tour-card {
  background: #16213e;
  border: 1px solid #2a3050;
  border-radius: 10px;
  padding: 16px 20px;
}
.tour-card.status-started { border-left: 3px solid #27ae60; }
.tour-card.status-created { border-left: 3px solid #f39c12; }
.tour-card.status-finished { border-left: 3px solid #5a6080; opacity: 0.8; }

.tour-card-head { display: flex; align-items: center; gap: 10px; margin-bottom: 10px; }
.tour-name { font-size: 15px; font-weight: 700; flex: 1; }
.tour-badge {
  font-size: 11px;
  font-weight: 700;
  text-transform: uppercase;
  padding: 2px 8px;
  border-radius: 12px;
}
.badge-created  { background: #f39c1233; color: #f39c12; }
.badge-started  { background: #27ae6033; color: #27ae60; }
.badge-finished { background: #5a608033; color: #9aaccc; }

.tour-meta { display: flex; gap: 16px; flex-wrap: wrap; font-size: 13px; color: #7080a0; margin-bottom: 12px; }
.tour-meta b { color: #c0d0e8; }
.tour-actions { display: flex; align-items: center; gap: 10px; }

.playing-badge {
  font-size: 13px;
  color: #27ae60;
  font-weight: 600;
  animation: pulse 1.5s ease-in-out infinite;
}
@keyframes pulse { 0%, 100% { opacity: 1; } 50% { opacity: 0.5; } }

/* ── Active list ─────────────────────────────────────────────────────── */
.active-list { display: flex; flex-direction: column; gap: 16px; }
.active-card {
  background: #16213e;
  border: 1px solid #2a3050;
  border-radius: 10px;
  padding: 14px 16px;
}
.active-header { display: flex; align-items: center; gap: 10px; margin-bottom: 12px; flex-wrap: wrap; }
.active-id { font-family: monospace; font-size: 12px; color: #80c0ff; }
.active-status { font-size: 11px; font-weight: 700; padding: 2px 8px; border-radius: 10px; }
.astatus-listening, .astatus-started { background: #27ae6033; color: #27ae60; }
.astatus-joining  { background: #f39c1233; color: #f39c12; }
.astatus-finished { background: #5a608033; color: #9aaccc; }
.astatus-error    { background: #c0392b33; color: #e74c3c; }
.active-diff { font-size: 12px; color: #6080a0; }

/* ── Games row ───────────────────────────────────────────────────────── */
.games-row {
  display: flex;
  gap: 16px;
  flex-wrap: wrap;
}

.game-block {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.game-info-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 11px;
}
.gid-label { font-family: monospace; color: #6080a0; }
.color-badge { padding: 1px 6px; border-radius: 8px; font-weight: 700; font-size: 11px; }
.cbadge-white { background: #2a3050; color: #e8e8e8; }
.cbadge-black { background: #1a2040; color: #b0c8e8; border: 1px solid #3a4060; }
.turn-badge { padding: 1px 6px; border-radius: 8px; font-size: 11px; font-weight: 700; }
.turn-mine { background: #1a4a2a; color: #5de88a; animation: pulse 1.2s ease-in-out infinite; }
.turn-opp  { background: #3a2a10; color: #f5ad3a; }

/* ── Mini board ──────────────────────────────────────────────────────── */
.mini-board {
  width: 192px;
  height: 192px;
  display: flex;
  flex-direction: column;
  border: 1px solid #3a4060;
  border-radius: 4px;
  overflow: hidden;
  flex-shrink: 0;
}
.board-waiting {
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: #8aa8cc;
  text-align: center;
  background: #0f1a30;
}
.board-row {
  display: flex;
  flex: 1;
}
.board-cell {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
}
.cell-light { background: #c8b07a; }
.cell-dark  { background: #8b5e3c; }
.piece { font-size: 15px; line-height: 1; user-select: none; }
.piece-white { color: #fff; text-shadow: 0 0 2px #000, 0 0 1px #000; }
.piece-black { color: #1a1a1a; text-shadow: 0 0 2px #fff8, 0 0 1px #fff4; }

/* ── Results modal ───────────────────────────────────────────────────── */
.modal-overlay {
  position: fixed; inset: 0;
  background: rgba(0,0,0,0.65);
  display: flex; align-items: center; justify-content: center;
  z-index: 100;
}
.modal {
  background: #16213e;
  border: 1px solid #3a4060;
  border-radius: 12px;
  padding: 24px;
  min-width: 420px;
  max-width: 600px;
  width: 90%;
}
.modal-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 16px; }
.modal-head h3 { margin: 0; font-size: 18px; }
.modal-close { background: none; border: none; color: #8090a8; font-size: 18px; cursor: pointer; }
.modal-close:hover { color: #e0d6c8; }

.results-table { width: 100%; border-collapse: collapse; font-size: 14px; }
.results-table th { text-align: left; padding: 6px 10px; color: #6080a0; font-size: 12px; text-transform: uppercase; border-bottom: 1px solid #2a3050; }
.results-table td { padding: 8px 10px; border-bottom: 1px solid #1a2540; }
.results-table tr:last-child td { border-bottom: none; }
.results-table tr:first-child td { font-weight: 700; color: #f0c040; }
</style>
