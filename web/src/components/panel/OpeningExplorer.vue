<template>
  <div class="explorer-panel" :class="{ embedded: alwaysOpen }">

    <!-- ── Header ────────────────────────────────────────────────────────── -->
    <button v-if="!alwaysOpen" class="explorer-header" @click="open = !open">
      <span class="explorer-title-row">
        <span class="explorer-icon">♜</span>
        <span class="explorer-title">Eröffnungs-Explorer</span>
        <span v-if="selected" class="explorer-eco-chip">{{ selected.eco }}</span>
      </span>
      <span class="collapse-arrow" :class="{ rotated: !open }">▾</span>
    </button>

    <Transition name="panel-slide">
      <div v-if="alwaysOpen || open" class="explorer-body">

        <!-- ── Search + ECO family buttons ─────────────────────────────── -->
        <div class="search-row">
          <input
            v-model="query"
            class="search-input"
            placeholder="Suche: Sizilianisch, Ruy Lopez…"
            @input="onQueryInput"
            @keydown.escape="clearSearch"
          />
          <button v-if="query" class="clear-btn" @click="clearSearch">✕</button>
        </div>

        <div class="eco-families">
          <button
            v-for="fam in ECO_FAMILIES"
            :key="fam.code"
            class="fam-btn"
            :class="{ active: activeFam === fam.code }"
            :title="fam.label"
            @click="browseFam(fam.code)"
          >{{ fam.code }}</button>
        </div>

        <!-- ── Loading / error ──────────────────────────────────────────── -->
        <div v-if="searching" class="explorer-msg">Suche…</div>
        <div v-else-if="searchError" class="explorer-err">{{ searchError }}</div>

        <!-- ── Results list ─────────────────────────────────────────────── -->
        <div v-else-if="results.length && !selected" class="results-list">
          <button
            v-for="o in results"
            :key="o.eco + o.name"
            class="result-row"
            @click="selectOpening(o)"
          >
            <span class="result-eco">{{ o.eco }}</span>
            <span class="result-name">{{ o.name }}</span>
          </button>
          <p v-if="results.length === 30" class="results-hint">
            Top 30 — Suche verfeinern für mehr Treffer
          </p>
        </div>

        <!-- ── Empty state ──────────────────────────────────────────────── -->
        <div v-else-if="!selected && !searching && !searchError" class="explorer-msg">
          Eröffnung suchen oder ECO-Familie wählen
        </div>

        <!-- ── Selected opening detail ─────────────────────────────────── -->
        <div v-if="selected" class="opening-detail">

          <!-- Back button -->
          <button class="back-btn" @click="clearSelected">‹ Zurück</button>

          <!-- Title -->
          <div class="opening-title-row">
            <span class="eco-badge">{{ selected.eco }}</span>
            <span class="opening-full-name">{{ selected.name }}</span>
          </div>

          <!-- Move chips — click to jump to that step -->
          <div class="move-chips">
            <span
              class="move-chip chip-start"
              :class="{ 'chip-active': currentStep === 0 }"
              @click="jumpTo(0)"
            >Start</span>
            <template v-for="(mv, i) in sanMoves" :key="i">
              <span class="chip-arrow">›</span>
              <span
                class="move-chip"
                :class="{
                  'chip-active':   currentStep === i + 1,
                  'chip-visited':  currentStep > i + 1,
                  'chip-future':   currentStep <= i
                }"
                @click="jumpTo(i + 1)"
              >
                <span class="chip-num">{{ Math.floor(i / 2) + 1 }}{{ i % 2 === 0 ? '.' : '…' }}</span>
                {{ mv }}
              </span>
            </template>
          </div>

          <!-- Step navigator -->
          <div class="step-nav">
            <button class="nav-btn" :disabled="currentStep === 0" @click="stepBack">◀</button>
            <span class="step-label">
              <template v-if="currentStep === 0">Ausgangsstellung</template>
              <template v-else>Zug {{ currentStep }} / {{ sanMoves.length }}</template>
            </span>
            <button class="nav-btn" :disabled="currentStep === sanMoves.length" @click="stepForward">▶</button>
          </div>

          <!-- Load to board -->
          <button
            class="load-board-btn"
            :disabled="loadingBoard"
            @click="loadToBoard"
          >
            <span v-if="loadingBoard">Lädt…</span>
            <span v-else-if="currentStep === 0">Startstellung laden</span>
            <span v-else>Stellung nach Zug {{ currentStep }} laden</span>
          </button>

          <!-- Move count / stats -->
          <p class="opening-pgn-text">{{ selected.pgn }}</p>

        </div>

      </div>
    </Transition>
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { useGameStore }    from '../../store/gameStore.js'
import { openingsService } from '../../services/openingsService.js'

const store = useGameStore()

// ── UI state ──────────────────────────────────────────────────────────────────

const props = defineProps({
  alwaysOpen: { type: Boolean, default: false }
})

const open        = ref(false)
const query       = ref('')
const results     = ref([])
const selected    = ref(null)
const currentStep = ref(0)
const searching   = ref(false)
const searchError = ref('')
const loadingBoard = ref(false)
const activeFam   = ref('')

let debounceTimer = null

// ── ECO families ──────────────────────────────────────────────────────────────

const ECO_FAMILIES = [
  { code: 'A', label: 'A: Flankeneröffnungen, Indisch' },
  { code: 'B', label: 'B: Halboffene Spiele (1.e4)' },
  { code: 'C', label: 'C: Offene Spiele (1.e4 e5)' },
  { code: 'D', label: 'D: Geschlossene Spiele (1.d4 d5)' },
  { code: 'E', label: 'E: Indische Systeme (1.d4 Sf6)' },
]

// ── SAN move extraction ───────────────────────────────────────────────────────

const sanMoves = computed(() => {
  if (!selected.value?.pgn) return []
  return selected.value.pgn
    .replace(/\d+\.\s*/g, ' ')
    .trim()
    .split(/\s+/)
    .filter(Boolean)
})

// ── Search ────────────────────────────────────────────────────────────────────

function onQueryInput() {
  clearTimeout(debounceTimer)
  activeFam.value = ''
  selected.value  = null
  if (!query.value.trim()) { results.value = []; searchError.value = ''; return }
  debounceTimer = setTimeout(runSearch, 320)
}

async function runSearch() {
  if (!query.value.trim()) return
  searching.value   = true
  searchError.value = ''
  try {
    results.value = await openingsService.search(query.value.trim())
  } catch {
    results.value   = []
    searchError.value = 'Keine Eröffnungen gefunden.'
  } finally {
    searching.value = false
  }
}

async function browseFam(code) {
  activeFam.value = code
  query.value     = ''
  selected.value  = null
  searching.value = true
  searchError.value = ''
  try {
    results.value = await openingsService.byEco(code)
  } catch {
    results.value   = []
    searchError.value = `Keine Einträge für ECO-Familie ${code}.`
  } finally {
    searching.value = false
  }
}

function clearSearch() {
  query.value       = ''
  results.value     = []
  searchError.value = ''
  activeFam.value   = ''
  selected.value    = null
}

// ── Opening selection + step navigation ─────────────────────────────────────

function selectOpening(o) {
  selected.value  = o
  currentStep.value = sanMoves.value.length  // start at end (full opening shown)
}

function clearSelected() {
  selected.value  = null
  currentStep.value = 0
}

function jumpTo(step) {
  currentStep.value = Math.max(0, Math.min(step, sanMoves.value.length))
}

function stepBack()    { if (currentStep.value > 0) currentStep.value-- }
function stepForward() { if (currentStep.value < sanMoves.value.length) currentStep.value++ }

// ── Load to board ─────────────────────────────────────────────────────────────

async function loadToBoard() {
  if (!selected.value) return
  loadingBoard.value = true
  try {
    // Reset to start
    await store.resetGame()
    // Apply opening moves up to currentStep
    const uciMoves = selected.value.moves ?? []
    for (let i = 0; i < currentStep.value && i < uciMoves.length; i++) {
      await store.makeMove(uciMoves[i])
    }
  } finally {
    loadingBoard.value = false
  }
}
</script>

<style scoped>
/* ── Panel wrapper ────────────────────────────────────────────────────── */
.explorer-panel {
  border: 1px solid #252220;
  border-radius: 7px;
  overflow: hidden;
  background: #111009;
}
.explorer-panel.embedded {
  border: none;
  border-radius: 0;
  background: transparent;
  flex: 1;
  display: flex;
  flex-direction: column;
}
.explorer-panel.embedded .explorer-body {
  flex: 1;
  overflow-y: auto;
}
.explorer-panel.embedded .explorer-body::-webkit-scrollbar { width: 3px; }
.explorer-panel.embedded .explorer-body::-webkit-scrollbar-thumb { background: #2a2720; border-radius: 3px; }

/* ── Header ──────────────────────────────────────────────────────────── */
.explorer-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 9px 12px;
  background: #181510;
  border: none;
  cursor: pointer;
  color: #a09888;
  transition: background .15s;
}
.explorer-header:hover { background: #201c14; color: #e0d8cc; }

.explorer-title-row { display: flex; align-items: center; gap: 6px; }
.explorer-icon  { font-size: 1rem; }
.explorer-title { font-size: .80rem; font-weight: 700; letter-spacing: .4px; }
.explorer-eco-chip {
  font-size: .68rem; font-weight: 800;
  background: #2a2010; color: #c89040;
  padding: 1px 5px; border-radius: 3px;
}
.collapse-arrow { font-size: .9rem; transition: transform .2s; }
.collapse-arrow.rotated { transform: rotate(-90deg); }

/* ── Body ────────────────────────────────────────────────────────────── */
.explorer-body {
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

/* ── Search ──────────────────────────────────────────────────────────── */
.search-row {
  display: flex;
  gap: 6px;
  align-items: center;
}
.search-input {
  flex: 1;
  font-size: .78rem;
  background: #1a1714;
  border: 1px solid #2e2a24;
  border-radius: 5px;
  color: #c8c0b4;
  padding: 5px 8px;
  outline: none;
  transition: border-color .15s;
}
.search-input:focus { border-color: #5a4a38; }
.search-input::placeholder { color: #4a4438; }

.clear-btn {
  background: none; border: none;
  color: #6a6058; cursor: pointer;
  font-size: .8rem; padding: 4px 6px;
  transition: color .15s;
}
.clear-btn:hover { color: #c8b898; }

/* ── ECO families ────────────────────────────────────────────────────── */
.eco-families {
  display: flex;
  gap: 4px;
}
.fam-btn {
  flex: 1;
  font-size: .75rem;
  font-weight: 800;
  padding: 4px 0;
  border: 1px solid #2a2620;
  border-radius: 5px;
  background: #181410;
  color: #786860;
  cursor: pointer;
  transition: all .15s;
  letter-spacing: .5px;
}
.fam-btn:hover { background: #221c14; color: #c8a860; border-color: #4a3a28; }
.fam-btn.active { background: #2a2010; color: #e0a840; border-color: #6a5030; }

/* ── Messages ────────────────────────────────────────────────────────── */
.explorer-msg {
  font-size: .75rem; color: #5a5248;
  text-align: center; padding: 6px 0;
}
.explorer-err {
  font-size: .75rem; color: #905050;
  text-align: center; padding: 4px 0;
}

/* ── Results ─────────────────────────────────────────────────────────── */
.results-list {
  display: flex;
  flex-direction: column;
  gap: 1px;
  max-height: 200px;
  overflow-y: auto;
}
.results-list::-webkit-scrollbar { width: 3px; }
.results-list::-webkit-scrollbar-thumb { background: #2e2a24; border-radius: 3px; }

.result-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 5px 6px;
  background: none;
  border: none;
  border-radius: 5px;
  cursor: pointer;
  text-align: left;
  width: 100%;
  transition: background .12s;
}
.result-row:hover { background: rgba(255,255,255,.05); }

.result-eco {
  font-size: .68rem; font-weight: 800;
  color: #c89040; background: #2a2010;
  padding: 1px 5px; border-radius: 3px;
  flex-shrink: 0;
}
.result-name {
  font-size: .77rem; color: #b0a898;
  white-space: nowrap; overflow: hidden;
  text-overflow: ellipsis;
}
.results-hint {
  font-size: .68rem; color: #5a5248;
  text-align: center; padding: 4px 0 0;
}

/* ── Opening detail ──────────────────────────────────────────────────── */
.opening-detail {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.back-btn {
  background: none; border: none;
  color: #7a7060; cursor: pointer;
  font-size: .75rem; padding: 0;
  text-align: left; transition: color .15s;
}
.back-btn:hover { color: #c8b898; }

.opening-title-row {
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
}
.eco-badge {
  font-size: .72rem; font-weight: 800;
  color: #e0a840; background: #2a2010;
  padding: 2px 7px; border-radius: 4px;
  flex-shrink: 0;
}
.opening-full-name {
  font-size: .82rem; font-weight: 700;
  color: #d0c8bc;
}

/* ── Move chips ──────────────────────────────────────────────────────── */
.move-chips {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 3px;
  padding: 6px 8px;
  background: #0e0c09;
  border-radius: 6px;
  border: 1px solid #1e1c18;
}

.chip-arrow { font-size: .6rem; color: #3a3630; flex-shrink: 0; }

.move-chip {
  font-size: .68rem;
  font-family: 'Courier New', monospace;
  padding: 2px 5px;
  border-radius: 3px;
  cursor: pointer;
  transition: all .12s;
  border: 1px solid transparent;
  white-space: nowrap;
}
.chip-num {
  font-size: .58rem;
  color: inherit;
  opacity: .6;
  margin-right: 1px;
}

.chip-start   { color: #786860; background: #1a1612; }
.chip-active  { color: #f0c860; background: #2a2010; border-color: #6a5030; }
.chip-visited { color: #88a060; background: #161c0e; }
.chip-future  { color: #4a4438; background: transparent; }

.move-chip:hover { background: #252018 !important; color: #e0d0b0 !important; }

/* ── Step navigator ──────────────────────────────────────────────────── */
.step-nav {
  display: flex;
  align-items: center;
  gap: 10px;
}
.nav-btn {
  width: 30px; height: 30px;
  display: flex; align-items: center; justify-content: center;
  background: #1e1a14; border: 1px solid #2e2a22;
  border-radius: 5px; color: #a09080;
  cursor: pointer; font-size: .85rem;
  transition: all .14s; flex-shrink: 0;
}
.nav-btn:hover:not(:disabled) { background: #2a2418; color: #e0c880; border-color: #5a4830; }
.nav-btn:disabled { opacity: .28; cursor: default; }

.step-label {
  flex: 1; text-align: center;
  font-size: .76rem; color: #9a9080;
  font-style: italic;
}

/* ── Load button ─────────────────────────────────────────────────────── */
.load-board-btn {
  font-size: .78rem; font-weight: 600;
  padding: 7px 10px;
  border-radius: 6px;
  border: 1px solid #4a6020;
  background: #182010;
  color: #88c050;
  cursor: pointer; width: 100%;
  transition: all .15s;
}
.load-board-btn:hover:not(:disabled) { background: #202e12; color: #b0e060; border-color: #6a8030; }
.load-board-btn:disabled { opacity: .4; cursor: default; }

/* ── PGN text ─────────────────────────────────────────────────────────── */
.opening-pgn-text {
  font-family: 'Courier New', monospace;
  font-size: .70rem;
  color: #5a5248;
  line-height: 1.6;
  margin: 0;
}

/* ── Transition ──────────────────────────────────────────────────────── */
.panel-slide-enter-active,
.panel-slide-leave-active { transition: max-height .25s ease, opacity .2s; overflow: hidden; max-height: 700px; }
.panel-slide-enter-from,
.panel-slide-leave-to     { max-height: 0; opacity: 0; }
</style>
