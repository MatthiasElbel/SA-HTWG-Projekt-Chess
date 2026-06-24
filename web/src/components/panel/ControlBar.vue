<template>
  <div class="control-bar">
    <!-- Row 1: game controls -->
    <div class="ctrl-row">
      <button
        class="ctrl-btn new-game-btn"
        :disabled="store.loading"
        v-tooltip.bottom="'Neues Spiel (Alt+R)'"
        @click="store.resetGame()"
      >
        <i class="pi pi-refresh"></i>
        <span>Neu</span>
      </button>

      <div class="ctrl-divider"></div>

      <button
        class="ctrl-btn icon-btn"
        :disabled="!store.canUndo || store.loading"
        v-tooltip.bottom="'Zug rückgängig (Ctrl+Z)'"
        @click="store.undoMove()"
      >
        <i class="pi pi-undo"></i>
      </button>
      <button
        class="ctrl-btn icon-btn"
        :disabled="!store.canRedo || store.loading"
        v-tooltip.bottom="'Wiederholen (Ctrl+Y)'"
        @click="store.redoMove()"
      >
        <i class="pi pi-redo"></i>
      </button>

      <div class="ctrl-divider"></div>

      <button
        class="ctrl-btn icon-btn"
        v-tooltip.bottom="'Brett drehen'"
        @click="store.flipped = !store.flipped"
      >
        <i class="pi pi-sort-alt"></i>
      </button>
    </div>

    <!-- Row 2: save controls -->
    <div class="ctrl-row">
      <button
        class="ctrl-btn save-btn"
        :class="saveStatusClass"
        :disabled="store.loading || store.saveStatus === 'saving'"
        v-tooltip.bottom="'Spiel speichern (Ctrl+S)'"
        @click="store.saveGame()"
      >
        <i :class="saveIcon"></i>
        <span>{{ saveLabel }}</span>
      </button>

      <button
        class="ctrl-btn autosave-btn"
        :class="{ active: store.autoSave }"
        v-tooltip.bottom="store.autoSave ? 'Auto-Speichern deaktivieren' : 'Nach jedem Zug automatisch speichern'"
        @click="store.autoSave = !store.autoSave"
      >
        <i class="pi pi-clock"></i>
        <span>Auto</span>
      </button>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useGameStore } from '../../store/gameStore.js'

const store = useGameStore()

const saveIcon = computed(() => {
  if (store.saveStatus === 'saving') return 'pi pi-spin pi-spinner'
  if (store.saveStatus === 'saved')  return 'pi pi-check'
  if (store.saveStatus === 'error')  return 'pi pi-times'
  return 'pi pi-save'
})

const saveLabel = computed(() => {
  if (store.saveStatus === 'saving') return 'Speichern…'
  if (store.saveStatus === 'saved')  return 'Gespeichert'
  if (store.saveStatus === 'error')  return 'Fehler'
  return 'Speichern'
})

const saveStatusClass = computed(() => ({
  'save-saved': store.saveStatus === 'saved',
  'save-error': store.saveStatus === 'error',
}))
</script>

<style scoped>
.control-bar {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1;
}

.ctrl-row {
  display: flex;
  align-items: center;
  gap: 4px;
}

/* ── Shared button base ───────────────────────────────────────────────── */
.ctrl-btn {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  border: 1px solid #2e2a26;
  border-radius: 6px;
  background: #1a1814;
  color: #a09888;
  cursor: pointer;
  transition: background .14s, color .14s, border-color .14s;
  font-size: .78rem;
  line-height: 1;
  padding: 6px 8px;
  white-space: nowrap;
}
.ctrl-btn i { font-size: .85rem; }
.ctrl-btn:hover:not(:disabled) {
  background: #252018;
  border-color: #4a4438;
  color: #e0d8cc;
}
.ctrl-btn:disabled { opacity: .35; cursor: default; }

/* ── New game gets a slight accent ───────────────────────────────────── */
.new-game-btn {
  flex: 1;
  font-weight: 600;
  letter-spacing: .3px;
}
.new-game-btn:hover:not(:disabled) {
  border-color: #5a4a38;
  color: #f0e8d8;
}

/* ── Icon-only buttons ────────────────────────────────────────────────── */
.icon-btn { padding: 6px 9px; }

/* ── Divider ──────────────────────────────────────────────────────────── */
.ctrl-divider {
  width: 1px;
  height: 18px;
  background: #2a2622;
  flex-shrink: 0;
}

/* ── Save button ──────────────────────────────────────────────────────── */
.save-btn {
  flex: 1;
  font-weight: 600;
  letter-spacing: .3px;
  transition: background .14s, color .14s, border-color .14s;
}
.save-btn:hover:not(:disabled) {
  border-color: #3a6a3a;
  color: #c0e8a0;
}
.save-btn.save-saved {
  border-color: #2a5a2a;
  color: #80c060;
  background: #0e1c0e;
}
.save-btn.save-error {
  border-color: #6a2a2a;
  color: #e08070;
  background: #1c0e0e;
}

/* ── Auto-save toggle ─────────────────────────────────────────────────── */
.autosave-btn {
  flex: 1;
  font-weight: 600;
}
.autosave-btn.active {
  border-color: #3a5a2a;
  color: #80c060;
  background: #0e1a0a;
}
.autosave-btn.active:hover:not(:disabled) {
  border-color: #4a7a3a;
  color: #a0e070;
}
</style>
