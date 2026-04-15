<template>
  <!-- Collapsible wrapper (hidden when alwaysOpen) -->
  <div class="puzzle-panel" :class="{ embedded: alwaysOpen }">

    <button v-if="!alwaysOpen" class="puzzle-header" @click="open = !open">
      <span class="puzzle-title-row">
        <span class="puzzle-icon">★</span>
        <span class="puzzle-title">Rätsel</span>
        <span v-if="puzzle" class="puzzle-rating-badge">{{ puzzle.rating }}</span>
      </span>
      <span class="collapse-arrow" :class="{ rotated: !open }">▾</span>
    </button>

    <div v-if="alwaysOpen || open" class="puzzle-body">

      <!-- ── Top controls ─────────────────��─────────────────────────────── -->
      <div class="puzzle-controls">
        <select v-model="selectedTheme" class="theme-select" @change="loadRandom">
          <option value="">Alle Themen</option>
          <option v-for="t in themes" :key="t" :value="t">{{ formatTheme(t) }}</option>
        </select>
        <button class="ctrl-icon-btn" title="Tägliches Rätsel" @click="loadDaily">☀</button>
        <button class="ctrl-icon-btn" title="Neues Zufallsrätsel" @click="loadRandom">↻</button>
      </div>

      <!-- ── Loading / error ──────────────────���────────────────────────── -->
      <div v-if="loading" class="puzzle-spinner">Lade Rätsel…</div>
      <div v-else-if="error" class="puzzle-error">{{ error }}</div>

      <!-- ── Puzzle card ───────────────────────────────────────────────── -->
      <template v-else-if="puzzle">

        <!-- Header: ECO-style chip + themes -->
        <div class="puzzle-meta-row">
          <span class="rating-badge">★ {{ puzzle.rating }}</span>
          <span
            v-for="th in (puzzle.themes ?? []).slice(0, 4)"
            :key="th"
            class="theme-badge"
          >{{ formatTheme(th) }}</span>
        </div>

        <!-- Instruction -->
        <div class="puzzle-instruction">
          <span class="side-indicator" :class="sideToMove">
            {{ sideToMove === 'white' ? '♔' : '♚' }}
          </span>
          <span>{{ sideToMove === 'white' ? 'Weiß' : 'Schwarz' }} am Zug</span>
          <span class="instruction-dash">—</span>
          <span>finde den besten Zug!</span>
        </div>

        <!-- Load to board -->
        <button class="load-board-btn" :class="{ loaded: boardLoaded }" :disabled="boardLoaded" @click="loadToBoard">
          <i class="pi" :class="boardLoaded ? 'pi-check' : 'pi-external-link'"></i>
          {{ boardLoaded ? 'Auf dem Brett' : 'Auf Brett laden' }}
        </button>

        <!-- ── Hint system ───────────────���──────────────────────────────── -->
        <div class="hints-section">
          <div class="hints-header">
            <span class="hints-label">Tipps</span>
            <span class="hints-count" v-if="hintsRevealed > 0">{{ hintsRevealed }}/{{ solutionMoves.length }}</span>
          </div>

          <!-- Revealed hints -->
          <TransitionGroup name="hint-appear" tag="div" class="hints-list">
            <div
              v-for="(mv, i) in solutionMoves.slice(0, hintsRevealed)"
              :key="i"
              class="hint-row"
            >
              <span class="hint-arrow">→</span>
              <span class="hint-num">Zug {{ i + 1 }}:</span>
              <code class="hint-move">{{ formatMove(mv, i) }}</code>
            </div>
          </TransitionGroup>

          <!-- Hint / solution buttons -->
          <div class="hint-btns">
            <button
              v-if="hintsRevealed < solutionMoves.length"
              class="hint-btn"
              @click="revealHint"
            >
              <span class="hint-btn-arrow">→</span>
              {{ hintsRevealed === 0 ? 'Tipp anzeigen' : 'Nächster Tipp' }}
            </button>
            <button
              v-if="hintsRevealed > 0"
              class="hint-reset-btn"
              @click="hintsRevealed = 0"
            >Tipps ausblenden</button>
          </div>
        </div>

        <!-- Lichess link -->
        <a v-if="puzzle.gameUrl" :href="puzzle.gameUrl" target="_blank" rel="noopener" class="game-link">
          Originalpartie ansehen ↗
        </a>

      </template>

      <!-- ── Empty state ───────────────────────────────────────────────── -->
      <div v-else class="puzzle-empty">
        Kein Rätsel geladen.
        <button class="inline-load" @click="loadRandom">Laden</button>
      </div>

    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, watch } from 'vue'
import { useGameStore }  from '../../store/gameStore.js'
import { puzzleService } from '../../services/puzzleService.js'

const props = defineProps({
  alwaysOpen: { type: Boolean, default: false }
})

const store = useGameStore()

const open          = ref(false)
const loading       = ref(false)
const error         = ref(null)
const puzzle        = ref(null)
const themes        = ref([])
const selectedTheme = ref('')
const boardLoaded   = ref(false)
const hintsRevealed = ref(0)

// ── Derived ──────────────────────────────────────────────────────────────────

const sideToMove = computed(() =>
  puzzle.value?.fen?.split(' ')[1] === 'w' ? 'white' : 'black'
)

const solutionMoves = computed(() => puzzle.value?.moves ?? [])

// ── Helpers ────────────────────────────────────────────────────────────────���─

function formatTheme(t) {
  return t.replace(/([A-Z])/g, ' $1').replace(/^./, s => s.toUpperCase()).trim()
}

function formatMove(uci, index) {
  // Display UCI move with an arrow: "e2 → e4"
  const from = uci.slice(0, 2)
  const to   = uci.slice(2, 4)
  const promo = uci.length === 5 ? `=${uci[4].toUpperCase()}` : ''
  return `${from} → ${to}${promo}`
}

function resetCard() {
  boardLoaded.value  = false
  hintsRevealed.value = 0
  error.value        = null
}

function revealHint() {
  if (hintsRevealed.value < solutionMoves.value.length)
    hintsRevealed.value++
}

// ── Fetching ───────────────────────────────────────────────────────────────��──

async function loadRandom() {
  loading.value = true
  resetCard()
  try {
    puzzle.value = await puzzleService.getRandom(
      selectedTheme.value ? { theme: selectedTheme.value } : {}
    )
  } catch {
    error.value  = 'Rätsel nicht verfügbar.'
    puzzle.value = null
  } finally {
    loading.value = false
  }
}

async function loadDaily() {
  loading.value = true
  resetCard()
  try {
    puzzle.value = await puzzleService.getDaily()
  } catch {
    error.value  = 'Tägliches Rätsel nicht verfügbar.'
    puzzle.value = null
  } finally {
    loading.value = false
  }
}

async function loadToBoard() {
  if (!puzzle.value?.fen || boardLoaded.value) return
  const result = await store.loadFen(puzzle.value.fen)
  if (result.ok) boardLoaded.value = true
}

async function fetchThemes() {
  try {
    const list = await puzzleService.getThemes()
    themes.value = Array.isArray(list) ? list.slice(0, 30) : []
  } catch {
    themes.value = []
  }
}

// ── Init ────────────────────────────────────────────────────────���─────────────

onMounted(() => fetchThemes())

// Load first puzzle when the panel opens
watch(open, (val) => {
  if (val && !puzzle.value && !loading.value) loadRandom()
})

// When used as always-open embedded tab, load immediately
if (props.alwaysOpen) loadRandom()
</script>

<style scoped>
/* ── Panel wrapper ──────────────────────��─────────────────────────────── */
.puzzle-panel {
  border: 1px solid #252220;
  border-radius: 7px;
  overflow: hidden;
  background: #111009;
}
.puzzle-panel.embedded {
  border: none;
  border-radius: 0;
  background: transparent;
  flex: 1;
  display: flex;
  flex-direction: column;
}

/* ── Collapsible header ──────────────────────────────────────────────── */
.puzzle-header {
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
.puzzle-header:hover { background: #201c14; color: #e0d8cc; }

.puzzle-title-row { display: flex; align-items: center; gap: 6px; }
.puzzle-icon  { font-size: .95rem; color: #c0a040; }
.puzzle-title { font-size: .80rem; font-weight: 700; letter-spacing: .4px; }
.puzzle-rating-badge {
  font-size: .68rem; font-weight: 800;
  background: #2a2010; color: #d0a040;
  padding: 1px 5px; border-radius: 3px;
}
.collapse-arrow { font-size: .9rem; transition: transform .2s; }
.collapse-arrow.rotated { transform: rotate(-90deg); }

/* ── Body ────────────────────────────────────────────────────────────── */
.puzzle-body {
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  flex: 1;
  overflow-y: auto;
}
.puzzle-body::-webkit-scrollbar { width: 3px; }
.puzzle-body::-webkit-scrollbar-thumb { background: #2a2720; border-radius: 3px; }

/* ── Controls ────────────────────────────────────────────────────────��─ */
.puzzle-controls { display: flex; gap: 5px; align-items: center; }
.theme-select {
  flex: 1; font-size: .75rem;
  background: #1a1712; border: 1px solid #2e2a24;
  color: #b0a898; border-radius: 5px; padding: 5px 7px;
  cursor: pointer;
}
.theme-select:focus { outline: none; border-color: #5a4a38; }

.ctrl-icon-btn {
  font-size: .9rem;
  background: #1e1a14; border: 1px solid #2e2a22;
  border-radius: 5px; color: #a09080;
  padding: 5px 8px; cursor: pointer;
  transition: all .14s;
}
.ctrl-icon-btn:hover { background: #2a2418; color: #e0c880; }

/* ── Spinner / error / empty ───────────────────────��─────────────────── */
.puzzle-spinner, .puzzle-empty {
  font-size: .78rem; color: #5a5248;
  text-align: center; padding: 12px 0;
}
.puzzle-error { font-size: .78rem; color: #905050; text-align: center; }
.inline-load {
  background: none; border: none;
  color: #7ab860; cursor: pointer;
  font-size: .78rem; text-decoration: underline; padding: 0 4px;
}

/* ── Meta row ────────────────────────────────────────────────────────── */
.puzzle-meta-row { display: flex; flex-wrap: wrap; gap: 5px; align-items: center; }
.rating-badge {
  font-size: .72rem; font-weight: 800;
  background: #2a2010; color: #e0a840;
  padding: 2px 7px; border-radius: 4px;
}
.theme-badge {
  font-size: .68rem;
  background: #141e2a; color: #6898c8;
  padding: 2px 6px; border-radius: 4px;
}

/* ── Instruction ─────────────────────────────────────────────────────── */
.puzzle-instruction {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: .80rem;
  color: #a0b888;
}
.side-indicator { font-size: 1.1rem; line-height: 1; }
.side-indicator.white { color: #f0f0e8; filter: drop-shadow(0 0 2px rgba(0,0,0,.8)); }
.side-indicator.black { color: #2a2010; filter: drop-shadow(0 0 2px rgba(255,220,150,.3)); }
.instruction-dash { color: #4a4440; }

/* ── Load button ────────────────────────────────���────────────────────── */
.load-board-btn {
  display: flex; align-items: center; justify-content: center;
  gap: 7px;
  font-size: .78rem; font-weight: 600;
  padding: 8px 12px; border-radius: 6px;
  border: 1px solid #4a6020; background: #182010; color: #88c050;
  cursor: pointer; width: 100%; transition: all .15s;
}
.load-board-btn i { font-size: .8rem; }
.load-board-btn:hover:not(:disabled) { background: #202e12; color: #b0e060; border-color: #6a8030; }
.load-board-btn.loaded {
  border-color: #3a5020; background: #141808; color: #6aaa40; cursor: default;
}

/* ── Hints ───────────────────────────────────────────────────────────── */
.hints-section {
  background: #0e0c09;
  border: 1px solid #1e1c18;
  border-radius: 7px;
  padding: 10px 12px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.hints-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.hints-label {
  font-size: .68rem;
  font-weight: 800;
  letter-spacing: 1.5px;
  text-transform: uppercase;
  color: #5a5248;
}
.hints-count { font-size: .68rem; color: #7a6a50; }

.hints-list { display: flex; flex-direction: column; gap: 4px; }

.hint-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 0;
}
.hint-arrow { font-size: 1rem; color: #6aaa40; flex-shrink: 0; }
.hint-num   { font-size: .70rem; color: #6a6050; flex-shrink: 0; }
.hint-move  {
  font-size: .80rem;
  font-family: 'Courier New', monospace;
  color: #d0b870;
  background: #201c10;
  padding: 2px 8px;
  border-radius: 4px;
  letter-spacing: 1px;
}

/* hint appear animation */
.hint-appear-enter-active { transition: opacity .25s, transform .25s; }
.hint-appear-enter-from   { opacity: 0; transform: translateX(-8px); }

.hint-btns {
  display: flex;
  gap: 6px;
  align-items: center;
  flex-wrap: wrap;
}

.hint-btn {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: .76rem; font-weight: 600;
  padding: 6px 12px; border-radius: 5px;
  border: 1px solid #3a5030; background: #162010; color: #78b850;
  cursor: pointer; transition: all .14s; flex: 1;
}
.hint-btn:hover { background: #1e2e14; color: #a0d870; border-color: #5a7840; }
.hint-btn-arrow { font-size: .9rem; }

.hint-reset-btn {
  font-size: .70rem; color: #5a5248;
  background: none; border: none;
  cursor: pointer; padding: 4px 6px;
  text-decoration: underline;
  transition: color .14s;
}
.hint-reset-btn:hover { color: #a09080; }

/* ── Game link ───────────────────────────────────────────────────────── */
.game-link {
  font-size: .70rem; color: #5a7a9a;
  text-decoration: none; text-align: right;
}
.game-link:hover { color: #78aacc; text-decoration: underline; }

/* ── Panel-slide transition (for collapsible) ────────────────────────── */
.panel-slide-enter-active,
.panel-slide-leave-active { transition: max-height .25s ease, opacity .2s; overflow: hidden; max-height: 700px; }
.panel-slide-enter-from,
.panel-slide-leave-to     { max-height: 0; opacity: 0; }
</style>
