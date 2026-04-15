<template>
  <Teleport to="body">
    <div class="promo-overlay" @click.self="emit('cancel')">
      <div class="promo-box">
        <p class="promo-title">Promote pawn to</p>
        <div class="promo-choices">
          <button
            v-for="p in pieces"
            :key="p.code"
            class="promo-btn"
            :title="p.label"
            @click="emit('select', p.code)"
          >
            {{ p.glyph }}
          </button>
        </div>
      </div>
    </div>
  </Teleport>
</template>

<script setup>
import { computed } from 'vue'
import { PIECE_UNICODE } from '../../utils/fenUtils.js'

const props = defineProps({
  /** 'white' | 'black' */
  color: { type: String, required: true }
})

const emit = defineEmits(['select', 'cancel'])

const pieces = computed(() => {
  const codes = props.color === 'white'
    ? ['Q', 'R', 'B', 'N']
    : ['q', 'r', 'b', 'n']
  const labels = { Q: 'Queen', R: 'Rook', B: 'Bishop', N: 'Knight' }
  return codes.map(c => ({
    code:  c,
    glyph: PIECE_UNICODE[c],
    label: labels[c.toUpperCase()]
  }))
})
</script>

<style scoped>
.promo-overlay {
  position: fixed;
  inset: 0;
  z-index: 500;
  background: rgba(0, 0, 0, .75);
  backdrop-filter: blur(4px);
  display: flex;
  align-items: center;
  justify-content: center;
}
.promo-box {
  background: var(--p-surface-900, #1a1916);
  border: 1px solid var(--p-surface-700, #2f2d29);
  border-radius: 14px;
  padding: 24px 28px;
  box-shadow: 0 24px 64px rgba(0,0,0,.85);
  text-align: center;
}
.promo-title {
  font-size: 11px;
  font-weight: 800;
  letter-spacing: 2px;
  text-transform: uppercase;
  color: var(--p-surface-400, #a1a1aa);
  margin: 0 0 18px;
}
.promo-choices {
  display: flex;
  gap: 14px;
}
.promo-btn {
  font-size: 54px;
  line-height: 1;
  padding: 10px 12px;
  background: var(--p-surface-800, #27272a);
  border: 2px solid transparent;
  border-radius: 12px;
  cursor: pointer;
  color: inherit;
  transition: all .15s;
  filter: drop-shadow(0 2px 4px rgba(0,0,0,.5));
}
.promo-btn:hover {
  border-color: var(--p-primary-400, #fbbf24);
  background: rgba(251,191,36,.08);
  transform: translateY(-4px) scale(1.1);
}
</style>
