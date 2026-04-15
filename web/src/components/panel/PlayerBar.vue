<template>
  <div class="player-bar" :class="{ active: isActive }">
    <span class="pawn">{{ color === 'white' ? '♙' : '♟' }}</span>
    <span class="name">{{ color === 'white' ? 'White' : 'Black' }}</span>
    <span class="captured">{{ capturedGlyphs }}</span>
    <span v-if="advantage > 0" class="adv">+{{ advantage }}</span>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { useGameStore } from '../../store/gameStore.js'

const props = defineProps({
  /** 'white' | 'black' */
  color: { type: String, required: true }
})

const store = useGameStore()

const isActive = computed(() =>
  !store.isGameOver && store.currentSide === props.color
)

const capturedGlyphs = computed(() => {
  const cap = props.color === 'white'
    ? store.captured.whiteCaptured
    : store.captured.blackCaptured
  return cap.join('') || ''
})

const advantage = computed(() => {
  const diff = store.captured.materialDiff
  return props.color === 'white'
    ? (diff > 0 ? diff : 0)
    : (diff < 0 ? -diff : 0)
})
</script>

<style scoped>
.player-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 4px;
  border-radius: 6px;
  border: 1px solid transparent;
  background: transparent;
  transition: border-color .2s;
  min-height: 38px;
}
.player-bar.active {
  border-color: rgba(245,158,11,.25);
  background: rgba(245,158,11,.04);
}
.pawn  { font-size: 20px; line-height: 1; flex-shrink: 0; }
.name  { font-weight: 700; font-size: 13px; flex-shrink: 0; }
.captured {
  flex: 1;
  font-size: 14px;
  letter-spacing: -1px;
  line-height: 1;
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.adv {
  font-size: 11px;
  font-weight: 800;
  color: var(--p-primary-400, #fbbf24);
  flex-shrink: 0;
}
</style>
