<template>
  <div class="game-history">

    <div class="history-toolbar">
      <button class="hist-btn refresh-btn" :disabled="loading" @click="load">
        <i :class="loading ? 'pi pi-spin pi-spinner' : 'pi pi-refresh'"></i>
        Aktualisieren
      </button>
      <span class="record-count">{{ records.length }} Partien</span>
    </div>

    <div v-if="error" class="hist-error">{{ error }}</div>

    <div v-if="!loading && records.length === 0 && !error" class="hist-empty">
      Noch keine gespeicherten Partien.<br/>
      Klicke <strong>Speichern</strong> oder aktiviere <strong>Auto-Speichern</strong>.
    </div>

    <div v-for="rec in records" :key="rec.id" class="record-card"
         :class="{ 'record-current': rec.id === store.sessionRecordId }">

      <div class="record-header">
        <span class="record-status" :class="statusClass(rec.status)">{{ statusLabel(rec.status) }}</span>
        <span class="record-date">{{ formatDate(rec.createdAt) }}</span>
        <span v-if="rec.id === store.sessionRecordId" class="record-live">● aktuell</span>
      </div>

      <div class="record-fen">{{ rec.fen }}</div>

      <div class="record-meta">
        <span class="record-moves">{{ rec.moves.length }} Züge</span>
        <span v-if="rec.moves.length" class="record-last-move">
          Letzter: {{ rec.moves[rec.moves.length - 1] }}
        </span>
      </div>

      <!-- PGN section -->
      <div v-if="rec.pgn" class="record-pgn-wrap">
        <button class="pgn-toggle" @click="togglePgn(rec.id)">
          <i :class="openPgn.has(rec.id) ? 'pi pi-chevron-up' : 'pi pi-chevron-down'"></i>
          PGN {{ openPgn.has(rec.id) ? 'ausblenden' : 'anzeigen' }}
        </button>
        <div v-if="openPgn.has(rec.id)" class="pgn-block">
          <pre class="pgn-text">{{ rec.pgn }}</pre>
          <button class="hist-btn copy-btn" @click="copyPgn(rec.id, rec.pgn)">
            <i :class="copied === rec.id ? 'pi pi-check' : 'pi pi-copy'"></i>
            {{ copied === rec.id ? 'Kopiert!' : 'Kopieren' }}
          </button>
        </div>
      </div>

      <div class="record-actions">
        <button class="hist-btn load-btn" @click="loadGame(rec)">
          <i class="pi pi-play"></i> Laden
        </button>
        <button class="hist-btn delete-btn" @click="deleteGame(rec.id)">
          <i class="pi pi-trash"></i>
        </button>
      </div>
    </div>

  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { apiService } from '../../services/apiService.js'
import { useGameStore } from '../../store/gameStore.js'

const store   = useGameStore()
const records = ref([])
const loading = ref(false)
const error   = ref(null)
const openPgn = reactive(new Set())
const copied  = ref(null)

function togglePgn(id) {
  if (openPgn.has(id)) openPgn.delete(id); else openPgn.add(id)
}

async function copyPgn(id, pgn) {
  await navigator.clipboard.writeText(pgn)
  copied.value = id
  setTimeout(() => { copied.value = null }, 2000)
}

async function load() {
  loading.value = true
  error.value   = null
  try {
    const result  = await apiService.listGames()
    records.value = result.slice().sort((a, b) => b.createdAt - a.createdAt)
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function loadGame(rec) {
  await store.loadGameRecord(rec.fen, rec.moves)
}

async function deleteGame(id) {
  await apiService.deleteGame(id)
  records.value = records.value.filter(r => r.id !== id)
  if (store.sessionRecordId === id) store.sessionRecordId = null
}

function formatDate(ts) {
  return new Date(ts).toLocaleString('de-DE', {
    day: '2-digit', month: '2-digit', year: 'numeric',
    hour: '2-digit', minute: '2-digit'
  })
}

function statusLabel(s) {
  return { InProgress: 'Läuft', Check: 'Schach', Checkmate: 'Matt', Stalemate: 'Patt', Draw: 'Remis' }[s] ?? s
}

function statusClass(s) {
  if (s === 'Checkmate' || s === 'Stalemate' || s === 'Draw') return 'status-over'
  if (s === 'Check') return 'status-check'
  return 'status-active'
}

onMounted(load)
</script>

<style scoped>
.game-history {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px 12px;
}

/* ── Toolbar ──────────────────────────────────────────────────────────── */
.history-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 4px;
}
.record-count {
  margin-left: auto;
  font-size: .70rem;
  color: #5a5248;
}

/* ── Buttons ──────────────────────────────────────────────────────────── */
.hist-btn {
  display: flex;
  align-items: center;
  gap: 5px;
  padding: 5px 10px;
  border: 1px solid #2e2a26;
  border-radius: 6px;
  background: #1a1814;
  color: #9a9080;
  font-size: .75rem;
  cursor: pointer;
  transition: all .14s;
}
.hist-btn:hover:not(:disabled) { background: #252018; color: #e0d8cc; border-color: #4a4438; }
.hist-btn:disabled { opacity: .35; cursor: default; }

.refresh-btn { font-weight: 600; }
.load-btn  { color: #80a070; border-color: #2a3a24; }
.load-btn:hover:not(:disabled) { background: #0e1a0a; color: #a0d080; border-color: #3a5a2a; }
.delete-btn { padding: 5px 8px; color: #8a5050; border-color: #3a2424; }
.delete-btn:hover:not(:disabled) { background: #1c0e0e; color: #d08070; border-color: #6a2a2a; }

/* ── Empty / error ────────────────────────────────────────────────────── */
.hist-empty {
  text-align: center;
  padding: 24px 12px;
  font-size: .78rem;
  color: #4a4540;
  line-height: 1.7;
}
.hist-error {
  font-size: .75rem;
  color: #d08070;
  padding: 8px 10px;
  background: #1c0e0e;
  border: 1px solid #4a1a14;
  border-radius: 6px;
}

/* ── Record cards ─────────────────────────────────────────────────────── */
.record-card {
  background: #161410;
  border: 1px solid #252220;
  border-radius: 8px;
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  transition: border-color .14s;
}
.record-card:hover { border-color: #3a3530; }
.record-card.record-current { border-color: #3a5a2a; background: #0e1a0a; }

.record-header {
  display: flex;
  align-items: center;
  gap: 8px;
}
.record-status {
  font-size: .66rem;
  font-weight: 800;
  padding: 2px 7px;
  border-radius: 4px;
  text-transform: uppercase;
  letter-spacing: .04em;
  flex-shrink: 0;
}
.status-active { background: #0e1a0a; color: #80c060; border: 1px solid #2a4820; }
.status-check  { background: #1a1200; color: #c08040; border: 1px solid #3a2808; }
.status-over   { background: #1a1010; color: #b08080; border: 1px solid #3a2020; }

.record-date  { font-size: .70rem; color: #4a4540; margin-left: auto; }
.record-live  { font-size: .66rem; color: #70aa50; font-weight: 700; }

.record-fen {
  font-size: .64rem;
  font-family: 'Courier New', monospace;
  color: #4a4840;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.record-meta {
  display: flex;
  gap: 10px;
  align-items: center;
}
.record-moves     { font-size: .72rem; color: #7a7060; font-weight: 600; }
.record-last-move { font-size: .68rem; color: #4a4840; font-family: 'Courier New', monospace; }

.record-actions {
  display: flex;
  gap: 6px;
  margin-top: 2px;
}

/* ── PGN section ──────────────────────────────────────────────────────── */
.record-pgn-wrap { display: flex; flex-direction: column; gap: 4px; }

.pgn-toggle {
  display: flex;
  align-items: center;
  gap: 5px;
  background: none;
  border: none;
  color: #6a7a8a;
  font-size: .70rem;
  cursor: pointer;
  padding: 2px 0;
  transition: color .12s;
}
.pgn-toggle:hover { color: #a0b0c0; }
.pgn-toggle i { font-size: .65rem; }

.pgn-block { display: flex; flex-direction: column; gap: 4px; }

.pgn-text {
  font-family: 'Courier New', monospace;
  font-size: .65rem;
  color: #7a8a9a;
  background: #0c0e10;
  border: 1px solid #1e2428;
  border-radius: 5px;
  padding: 8px;
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 120px;
  overflow-y: auto;
  line-height: 1.5;
}

.copy-btn { color: #6a8070; border-color: #2a3830; align-self: flex-start; }
.copy-btn:hover:not(:disabled) { background: #0e1a14; color: #90c0a0; border-color: #3a5848; }
</style>
