<template>
  <div class="control-bar">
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
</template>

<script setup>
import { useGameStore } from '../../store/gameStore.js'
const store = useGameStore()
</script>

<style scoped>
.control-bar {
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
</style>
