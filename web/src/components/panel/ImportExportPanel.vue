<template>
  <div class="ie-card">
    <div class="ie-tabs">
      <button class="tab-btn" :class="{ active: tab === 'fen' }" @click="tab = 'fen'">FEN</button>
      <button class="tab-btn" :class="{ active: tab === 'pgn' }" @click="tab = 'pgn'">PGN</button>
    </div>

    <!-- ── FEN tab ─────────────────────────────────────────────────────── -->
    <div v-if="tab === 'fen'" class="tab-body">
      <div class="fen-display" @click="copyFen" title="Click to copy">
        <span class="fen-text">{{ fenDisplayHtml }}</span>
        <i class="pi pi-copy fen-copy-icon" />
      </div>
      <div class="row">
        <InputText
          v-model="fenInput"
          placeholder="Paste FEN to load…"
          class="mono-input"
          spellcheck="false"
          @keydown.enter="loadFenFromInput"
        />
        <Button label="Load" size="small" @click="loadFenFromInput" :loading="store.loading" />
      </div>
      <div class="row row-end">
        <Button label="Copy FEN" icon="pi pi-copy" size="small" text @click="copyFen" />
        <Button label="Export .fen" icon="pi pi-download" size="small" text @click="exportFen" />
      </div>
    </div>

    <!-- ── PGN tab ─────────────────────────────────────────────────────── -->
    <div v-if="tab === 'pgn'" class="tab-body">
      <div class="row row-end">
        <Button label="Import PGN" icon="pi pi-upload"   size="small" text @click="showImport = true" />
        <Button label="Export .pgn" icon="pi pi-download" size="small" text @click="exportPgn" />
      </div>
    </div>
  </div>

  <!-- ── PGN Import Dialog ──────────────────────────────────────────────── -->
  <Dialog
    v-model:visible="showImport"
    header="Import PGN"
    :modal="true"
    :style="{ width: '520px' }"
    :breakpoints="{ '640px': '95vw' }"
  >
    <div class="import-body">
      <p class="import-hint">
        Paste PGN text or load a <code>.pgn</code> file.
        Moves must be in <strong>coordinate notation</strong> (e2e4, Nf3) or standard SAN if the backend supports it.
      </p>
      <Textarea
        v-model="pgnInput"
        rows="10"
        class="pgn-textarea"
        placeholder="[Event &quot;?&quot;]&#10;[White &quot;?&quot;]&#10;[Black &quot;?&quot;]&#10;&#10;1. e4 e5 2. Nf3 ..."
        spellcheck="false"
        auto-resize
      />
      <div class="row" style="margin-top:10px">
        <Button
          label="Load from file"
          icon="pi pi-folder-open"
          severity="secondary"
          @click="triggerFileInput"
        />
        <input
          ref="fileInputRef"
          type="file"
          accept=".pgn,.txt"
          class="hidden-file-input"
          @change="onFileSelect"
        />
      </div>
      <div v-if="importError" class="import-error">{{ importError }}</div>
      <div v-if="importProgress" class="import-progress">{{ importProgress }}</div>
    </div>
    <template #footer>
      <Button label="Cancel" text @click="closeImport" />
      <Button
        label="Import"
        icon="pi pi-check"
        :loading="importLoading"
        :disabled="!pgnInput.trim()"
        @click="doImportPgn"
      />
    </template>
  </Dialog>
</template>

<script setup>
import { ref, computed } from 'vue'
import InputText from 'primevue/inputtext'
import Button    from 'primevue/button'
import Dialog    from 'primevue/dialog'
import Textarea  from 'primevue/textarea'
import { useToast }     from 'primevue/usetoast'
import { useGameStore } from '../../store/gameStore.js'
import { fenSide }      from '../../utils/fenUtils.js'

const store = useGameStore()
const toast = useToast()

// ── Tabs ───────────────────────────────────────────────────────────────────
const tab = ref('fen')

// ── FEN ────────────────────────────────────────────────────────────────────
const fenInput = ref('')

const fenDisplayHtml = computed(() => {
  const fen = store.gameState?.fen ?? ''
  return fen
})

async function copyFen() {
  try {
    const { fen } = await store.fetchFen().then(f => ({ fen: f })).catch(() => ({ fen: store.gameState?.fen ?? '' }))
    await navigator.clipboard.writeText(store.gameState?.fen ?? '')
    toast.add({ severity: 'success', summary: 'Copied', detail: 'FEN copied', life: 2000 })
  } catch {
    toast.add({ severity: 'error', summary: 'Error', detail: 'Copy failed', life: 2500 })
  }
}

async function loadFenFromInput() {
  const fen = fenInput.value.trim()
  if (!fen) return
  const result = await store.loadFen(fen)
  if (result.ok) {
    fenInput.value = ''
    toast.add({ severity: 'success', summary: 'Loaded', detail: 'Position loaded', life: 2000 })
  } else {
    toast.add({ severity: 'error', summary: 'Error', detail: result.error || 'Invalid FEN', life: 4000 })
  }
}

function exportFen() {
  const fen = store.gameState?.fen
  if (!fen) return
  downloadText(fen, 'position.fen', 'text/plain')
}

// ── PGN Import ─────────────────────────────────────────────────────────────
const showImport    = ref(false)
const pgnInput      = ref('')
const importLoading = ref(false)
const importError   = ref('')
const importProgress = ref('')
const fileInputRef  = ref(null)

function closeImport() {
  showImport.value    = false
  pgnInput.value      = ''
  importError.value   = ''
  importProgress.value = ''
}

function triggerFileInput() { fileInputRef.value?.click() }

function onFileSelect(e) {
  const file = e.target.files?.[0]
  if (!file) return
  const reader = new FileReader()
  reader.onload = ev => { pgnInput.value = ev.target.result }
  reader.readAsText(file)
  e.target.value = ''   // reset so same file can be reloaded
}

async function doImportPgn() {
  importError.value    = ''
  importProgress.value = 'Importing…'
  importLoading.value  = true
  const result = await store.importPgn(pgnInput.value)
  importLoading.value = false

  if (result.ok) {
    importProgress.value = ''
    toast.add({
      severity: 'success',
      summary:  'Imported',
      detail:   `${result.applied} move${result.applied !== 1 ? 's' : ''} replayed`,
      life: 3000
    })
    closeImport()
  } else {
    importProgress.value = ''
    importError.value = result.error ?? 'Import failed'
  }
}

// ── PGN Export ─────────────────────────────────────────────────────────────
async function exportPgn() {
  try {
    const pgn = await store.fetchPgn()
    downloadText(pgn, 'game.pgn', 'text/plain')
  } catch {
    toast.add({ severity: 'error', summary: 'Error', detail: 'Export failed', life: 3000 })
  }
}

// ── Helpers ────────────────────────────────────────────────────────────────
function downloadText(text, filename, mime) {
  const a  = document.createElement('a')
  a.href   = URL.createObjectURL(new Blob([text], { type: mime }))
  a.download = filename
  a.click()
  URL.revokeObjectURL(a.href)
}
</script>

<style scoped>
.ie-card {
  padding: 4px 0;
  border-radius: 6px;
  border: none;
  background: transparent;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.ie-tabs {
  display: flex;
  gap: 2px;
  border-bottom: 1px solid var(--p-surface-700, #2f2d29);
  margin-bottom: 4px;
}
.tab-btn {
  background: none;
  border: none;
  color: var(--p-surface-500, #71717a);
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 2px;
  text-transform: uppercase;
  padding: 4px 12px 6px;
  cursor: pointer;
  border-bottom: 2px solid transparent;
  margin-bottom: -1px;
  transition: all .15s;
}
.tab-btn.active {
  color: var(--p-primary-400, #fbbf24);
  border-bottom-color: var(--p-primary-400, #fbbf24);
}
.tab-body { display: flex; flex-direction: column; gap: 7px; }
.row { display: flex; gap: 6px; align-items: center; }
.row-end { justify-content: flex-end; }
.fen-display {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  cursor: pointer;
  padding: 6px 8px;
  background: var(--p-surface-800, #27272a);
  border-radius: 6px;
  transition: background .15s;
}
.fen-display:hover { background: var(--p-surface-700, #2f2d29); }
.fen-text {
  font-family: 'Courier New', monospace;
  font-size: 9.5px;
  line-height: 1.7;
  color: var(--p-surface-400, #a1a1aa);
  word-break: break-all;
  flex: 1;
}
.fen-copy-icon { font-size: 11px; color: var(--p-surface-500); margin-top: 2px; flex-shrink: 0; }
.mono-input { font-family: 'Courier New', monospace; font-size: 11px; flex: 1; }

/* Dialog internals */
.import-body { display: flex; flex-direction: column; gap: 10px; }
.import-hint { font-size: 12px; color: var(--p-surface-400, #a1a1aa); line-height: 1.5; }
.import-hint code { background: var(--p-surface-800); padding: 1px 5px; border-radius: 3px; }
.pgn-textarea { width: 100%; font-family: 'Courier New', monospace; font-size: 11px; }
.import-error    { color: var(--p-red-400, #f87171); font-size: 12px; }
.import-progress { color: var(--p-primary-400, #fbbf24); font-size: 12px; }
.hidden-file-input { display: none; }
</style>
