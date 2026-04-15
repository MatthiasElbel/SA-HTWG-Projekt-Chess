<template>
  <div class="status-row">
    <span class="dot" :class="dotClass" />
    <span class="status-text">{{ statusText }}</span>
    <Tag v-if="tagLabel" :value="tagLabel" :severity="tagSeverity" class="status-tag" />
  </div>
</template>

<script setup>
import { computed } from 'vue'
import Tag from 'primevue/tag'
import { useGameStore } from '../../store/gameStore.js'

const store = useGameStore()

const statusText = computed(() => {
  const s    = store.status
  const side = store.currentSide
  const cap  = side === 'white' ? 'White' : 'Black'
  if (s === 'Checkmate') return side === 'white' ? '♛ Black wins!' : '♕ White wins!'
  if (s === 'Stalemate') return '½ — Stalemate'
  if (s === 'Draw')      return '½ — Draw'
  if (s === 'Check')     return `${cap} to move — Check!`
  return `${cap} to move`
})

const tagLabel = computed(() => {
  const s = store.status
  if (s === 'InProgress') return null
  return s
})

const tagSeverity = computed(() => {
  const s = store.status
  if (s === 'Check')     return 'warn'
  if (s === 'Checkmate') return 'danger'
  return 'secondary'
})

const dotClass = computed(() => ({
  'dot-active': !store.isGameOver,
  'dot-dead':    store.isGameOver,
  'dot-check':   store.status === 'Check',
}))
</script>

<style scoped>
.status-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 4px;
  border-radius: 6px;
  border: none;
  background: transparent;
  min-height: 32px;
}
.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
  background: var(--p-surface-500, #71717a);
}
.dot-active {
  background: var(--p-primary-400, #fbbf24);
  animation: blink 1.8s ease-in-out infinite;
}
.dot-check  { background: #ef4444; }
.dot-dead   { background: var(--p-surface-600, #52525b); animation: none; }
@keyframes blink { 0%,100%{opacity:1} 50%{opacity:.35} }
.status-text {
  flex: 1;
  font-size: 13px;
  font-weight: 600;
}
.status-tag { font-size: 10px; }
</style>
