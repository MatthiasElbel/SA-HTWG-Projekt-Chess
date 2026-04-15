<template>
  <Transition name="badge-fade">
    <div v-if="opening || loading" class="opening-badge">
      <span class="eco-chip" v-if="opening">{{ opening.eco }}</span>
      <span class="opening-name" v-if="opening">
        {{ opening.name }}
        <span v-if="opening.partial" class="partial-hint">(Variante)</span>
      </span>
      <span v-if="loading && !opening" class="opening-loading">Eröffnung wird gesucht…</span>
    </div>
  </Transition>
</template>

<script setup>
import { ref, watch } from 'vue'
import { useGameStore }    from '../../store/gameStore.js'
import { openingsService } from '../../services/openingsService.js'

const store   = useGameStore()
const opening = ref(null)
const loading = ref(false)

let debounceTimer = null

watch(
  () => store.moveHistory,
  (moves) => {
    clearTimeout(debounceTimer)
    if (!moves || moves.length === 0) {
      opening.value = null
      return
    }
    debounceTimer = setTimeout(() => lookup(moves), 350)
  },
  { immediate: true }
)

async function lookup(moves) {
  // Convert SAN history to raw UCI-ish moves for the openings service.
  // The gameStore exposes the raw FEN — use that for a more accurate lookup.
  loading.value = true
  try {
    const result = store.gameState?.fen
      ? await openingsService.byFen(store.gameState.fen)
      : null
    opening.value = result ?? null
  } catch {
    opening.value = null
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.opening-badge {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 4px;
  border-radius: 6px;
  border: none;
  background: transparent;
  min-height: 26px;
  overflow: hidden;
}

.eco-chip {
  font-size: 9px;
  font-weight: 800;
  letter-spacing: 1px;
  text-transform: uppercase;
  color: #6ec66e;
  background: #1a3a1a;
  padding: 2px 6px;
  border-radius: 4px;
  flex-shrink: 0;
}

.opening-name {
  font-size: 11px;
  color: #a8c890;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  flex: 1;
}

.partial-hint {
  font-size: 9px;
  color: #6a7a60;
  font-style: italic;
}

.opening-loading {
  font-size: 10px;
  color: #4a5a40;
  font-style: italic;
}

.badge-fade-enter-active,
.badge-fade-leave-active { transition: opacity .3s, transform .3s; }
.badge-fade-enter-from,
.badge-fade-leave-to     { opacity: 0; transform: translateY(-4px); }
</style>
