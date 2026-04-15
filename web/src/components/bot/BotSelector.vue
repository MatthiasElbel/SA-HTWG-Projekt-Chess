<template>
  <Teleport to="body">
    <Transition name="overlay-fade">
      <div v-if="visible" class="selector-overlay" @click.self="close">
        <div class="selector-modal">

          <header class="modal-header">
            <h2>Wähle deinen Gegner</h2>
            <button class="close-btn" @click="close" aria-label="Schließen">✕</button>
          </header>

          <!-- Service offline warning -->
          <div v-if="!botStore.serviceOnline" class="offline-banner">
            Bot-Service nicht erreichbar — starte
            <code>cd bot-service && python main.py</code>
          </div>

          <div class="bot-grid">
            <button
              v-for="bot in botStore.availableBots"
              :key="bot.id"
              class="bot-card"
              :class="{ selected: botStore.selectedBotId === bot.id }"
              :disabled="!botStore.serviceOnline"
              @click="pick(bot.id)"
            >
              <span class="bot-avatar">{{ bot.avatar }}</span>
              <span class="bot-name">{{ bot.name }}</span>
              <span class="bot-difficulty" :class="`diff-${bot.difficulty}`">
                {{ diffLabel(bot.difficulty) }}
              </span>
              <p class="bot-desc">{{ bot.description }}</p>
            </button>
          </div>

          <footer class="modal-footer">
            <button class="btn-secondary" @click="close">Abbrechen</button>
          </footer>

        </div>
      </div>
    </Transition>
  </Teleport>
</template>

<script setup>
import { useBotStore } from '../../store/botStore.js'

const props = defineProps({
  visible: { type: Boolean, required: true }
})
const emit = defineEmits(['close'])

const botStore = useBotStore()

function close() { emit('close') }

async function pick(id) {
  await botStore.selectBot(id)
  emit('close')
}

function diffLabel(d) {
  return { easy: 'Anfänger', medium: 'Mittel', chaos: 'Chaotisch', hard: 'Experte' }[d] ?? d
}
</script>

<style scoped>
/* ── Overlay ────────────────────────────────────────────────────────────── */
.selector-overlay {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, .72);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 1000;
  backdrop-filter: blur(4px);
}

/* ── Modal ──────────────────────────────────────────────────────────────── */
.selector-modal {
  background: #1a1712;
  border: 1px solid #3a352e;
  border-radius: 16px;
  padding: 28px 32px;
  width: min(680px, 94vw);
  max-height: 88vh;
  overflow-y: auto;
  box-shadow: 0 24px 80px rgba(0,0,0,.7);
}

.modal-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 20px;
}

.modal-header h2 {
  font-size: 1.25rem;
  font-weight: 600;
  color: #f0ede8;
  letter-spacing: .3px;
}

.close-btn {
  background: none;
  border: none;
  color: #888;
  font-size: 1.1rem;
  cursor: pointer;
  padding: 4px 8px;
  border-radius: 6px;
  transition: color .15s, background .15s;
}
.close-btn:hover { color: #f0ede8; background: #2a2620; }

/* ── Offline banner ─────────────────────────────────────────────────────── */
.offline-banner {
  background: #2a1a0a;
  border: 1px solid #6b3a1a;
  border-radius: 8px;
  padding: 10px 14px;
  margin-bottom: 18px;
  font-size: .82rem;
  color: #e8a060;
}
.offline-banner code {
  background: #3a2510;
  padding: 1px 5px;
  border-radius: 4px;
  font-family: monospace;
}

/* ── Bot grid ───────────────────────────────────────────────────────────── */
.bot-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(180px, 1fr));
  gap: 14px;
  margin-bottom: 24px;
}

.bot-card {
  background: #141210;
  border: 2px solid #2a2620;
  border-radius: 12px;
  padding: 20px 14px 16px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  transition: border-color .2s, background .2s, transform .15s;
  text-align: center;
}

.bot-card:hover:not(:disabled) {
  border-color: #5a4e3e;
  background: #1e1a16;
  transform: translateY(-2px);
}

.bot-card.selected {
  border-color: var(--p-primary-400, #86a860);
  background: #1a2016;
}

.bot-card:disabled {
  opacity: .4;
  cursor: not-allowed;
}

.bot-avatar {
  font-size: 2.6rem;
  line-height: 1;
  margin-bottom: 4px;
}

.bot-name {
  font-size: .95rem;
  font-weight: 600;
  color: #f0ede8;
}

.bot-difficulty {
  font-size: .7rem;
  font-weight: 600;
  letter-spacing: .5px;
  text-transform: uppercase;
  padding: 2px 8px;
  border-radius: 20px;
}
.diff-easy   { background: #1a3a1a; color: #6ec66e; }
.diff-medium { background: #2a2a10; color: #c6c060; }
.diff-chaos  { background: #3a1a2a; color: #c660a0; }
.diff-hard   { background: #3a1a1a; color: #c66060; }

.bot-desc {
  font-size: .78rem;
  color: #8a8070;
  line-height: 1.4;
  margin-top: 4px;
}

/* ── Footer ─────────────────────────────────────────────────────────────── */
.modal-footer {
  display: flex;
  justify-content: flex-end;
}

.btn-secondary {
  background: #2a2620;
  border: 1px solid #3a352e;
  color: #b0a898;
  padding: 8px 18px;
  border-radius: 8px;
  cursor: pointer;
  font-size: .85rem;
  transition: background .15s, color .15s;
}
.btn-secondary:hover { background: #3a352e; color: #f0ede8; }

/* ── Transitions ─────────────────────────────────────────────────────────── */
.overlay-fade-enter-active,
.overlay-fade-leave-active { transition: opacity .2s ease; }
.overlay-fade-enter-from,
.overlay-fade-leave-to    { opacity: 0; }
</style>
