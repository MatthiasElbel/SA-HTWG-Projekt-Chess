<template>
  <div class="move-input-card">
    <span class="section-label">Move</span>
    <div class="input-row">
      <InputText
        ref="inputRef"
        v-model="notation"
        class="move-field"
        placeholder="e2e4 · Nf3 · a7a8Q"
        maxlength="6"
        autocomplete="off"
        spellcheck="false"
        :disabled="store.isGameOver || store.loading"
        @keydown.enter="submit"
      />
      <Button
        icon="pi pi-arrow-right"
        :disabled="!notation.trim() || store.isGameOver || store.loading"
        :loading="store.loading"
        @click="submit"
        v-tooltip.top="'Send move (Enter)'"
      />
    </div>
    <small v-if="store.error" class="error-msg">{{ store.error }}</small>
  </div>
</template>

<script setup>
import { ref } from 'vue'
import InputText from 'primevue/inputtext'
import Button    from 'primevue/button'
import { useGameStore } from '../../store/gameStore.js'

const store    = useGameStore()
const notation = ref('')
const inputRef = ref(null)

async function submit() {
  const mv = notation.value.trim()
  if (!mv || store.isGameOver) return
  notation.value = ''
  const ok = await store.makeMove(mv)
  if (ok) inputRef.value?.$el?.focus()
}
</script>

<style scoped>
.move-input-card {
  padding: 4px 0 8px;
  border-radius: 6px;
  border: none;
  background: transparent;
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.section-label {
  font-size: 9px;
  font-weight: 800;
  letter-spacing: 2.5px;
  text-transform: uppercase;
  color: var(--p-surface-500, #71717a);
}
.input-row {
  display: flex;
  gap: 6px;
}
.move-field {
  flex: 1;
  font-family: 'Courier New', monospace;
  letter-spacing: 2px;
  font-size: 15px;
}
.error-msg {
  color: var(--p-red-400, #f87171);
  font-size: 11px;
}
</style>
