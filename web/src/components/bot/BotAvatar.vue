<template>
  <Transition name="avatar-slide">
    <div v-if="botStore.isActive" class="bot-avatar-root">

      <!-- Speech bubble -->
      <Transition name="bubble-pop">
        <div v-if="bubbleText" class="speech-bubble">
          <span class="bubble-text">{{ bubbleText }}</span>
          <button class="bubble-dismiss" @click="dismiss" aria-label="Schließen">✕</button>
        </div>
      </Transition>

      <!-- Thinking indicator (dots) -->
      <Transition name="bubble-pop">
        <div v-if="botStore.isThinking && !bubbleText" class="speech-bubble thinking">
          <span class="dot" />
          <span class="dot" />
          <span class="dot" />
        </div>
      </Transition>

      <!-- Avatar circle -->
      <div class="avatar-circle" :class="{ pulsing: botStore.isThinking }">
        <span class="avatar-emoji">{{ botStore.botInfo?.avatar ?? '🤖' }}</span>
      </div>

      <!-- Bot name + status -->
      <div class="avatar-label">
        <span class="bot-name">{{ botStore.botInfo?.name ?? 'Bot' }}</span>
        <span v-if="botStore.isThinking" class="status-thinking">denkt…</span>
        <button class="quit-btn" @click="quit" title="Bot-Modus beenden">✕</button>
      </div>

    </div>
  </Transition>
</template>

<script setup>
import { ref, watch }   from 'vue'
import { useBotStore }  from '../../store/botStore.js'

const botStore = useBotStore()

/** Displayed bubble text — drives typing animation */
const bubbleText = ref(null)
let   typingTimer = null

watch(() => botStore.message, (newMsg) => {
  clearTimeout(typingTimer)
  if (!newMsg) { bubbleText.value = null; return }

  // Simulate typing: show message after a short pause
  bubbleText.value = null
  typingTimer = setTimeout(() => {
    bubbleText.value = newMsg
  }, 150)
})

function dismiss() {
  bubbleText.value    = null
  botStore.message    = null
}

function quit() {
  botStore.disableBot()
}
</script>

<style scoped>
/* ── Root: fixed bottom-left ─────────────────────────────────────────────── */
.bot-avatar-root {
  position: fixed;
  bottom: 24px;
  left: 24px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  z-index: 500;
  user-select: none;
}

/* ── Avatar circle ───────────────────────────────────────────────────────── */
.avatar-circle {
  width: 72px;
  height: 72px;
  border-radius: 50%;
  background: linear-gradient(145deg, #2a2620, #1a1712);
  border: 2px solid #4a4036;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 4px 20px rgba(0,0,0,.6);
  transition: border-color .3s, box-shadow .3s;
}

.avatar-circle.pulsing {
  border-color: var(--p-primary-400, #86a860);
  box-shadow: 0 0 0 0 rgba(134,168,96,.5);
  animation: pulse 1.2s ease-out infinite;
}

@keyframes pulse {
  0%   { box-shadow: 0 0 0 0   rgba(134,168,96,.5); }
  70%  { box-shadow: 0 0 0 12px rgba(134,168,96,.0); }
  100% { box-shadow: 0 0 0 0   rgba(134,168,96,.0); }
}

.avatar-emoji {
  font-size: 2.2rem;
  line-height: 1;
}

/* ── Label row ───────────────────────────────────────────────────────────── */
.avatar-label {
  display: flex;
  align-items: center;
  gap: 6px;
}

.bot-name {
  font-size: .78rem;
  font-weight: 600;
  color: #c8b898;
  letter-spacing: .3px;
}

.status-thinking {
  font-size: .7rem;
  color: var(--p-primary-400, #86a860);
  font-style: italic;
}

.quit-btn {
  background: none;
  border: none;
  color: #554e46;
  font-size: .7rem;
  cursor: pointer;
  padding: 1px 4px;
  border-radius: 4px;
  line-height: 1;
  transition: color .15s;
}
.quit-btn:hover { color: #e06060; }

/* ── Speech bubble ───────────────────────────────────────────────────────── */
.speech-bubble {
  position: absolute;
  bottom: calc(100% + 4px);
  left: 0;
  min-width: 220px;
  max-width: 300px;
  background: #242018;
  border: 1px solid #4a4036;
  border-radius: 14px 14px 14px 4px;
  padding: 12px 14px;
  box-shadow: 0 6px 24px rgba(0,0,0,.5);
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.bubble-text {
  font-size: .82rem;
  line-height: 1.5;
  color: #e8e0d0;
  flex: 1;
  white-space: pre-wrap;
  word-break: break-word;
}

.bubble-dismiss {
  background: none;
  border: none;
  color: #554e46;
  font-size: .7rem;
  cursor: pointer;
  padding: 0 2px;
  flex-shrink: 0;
  line-height: 1;
  margin-top: 2px;
  transition: color .15s;
}
.bubble-dismiss:hover { color: #e06060; }

/* Thinking dots */
.speech-bubble.thinking {
  padding: 14px 18px;
  gap: 6px;
  align-items: center;
  justify-content: center;
  min-width: 80px;
}

.dot {
  width: 8px;
  height: 8px;
  background: var(--p-primary-400, #86a860);
  border-radius: 50%;
  display: inline-block;
  animation: bounce 1.2s ease-in-out infinite;
}
.dot:nth-child(2) { animation-delay: .2s; }
.dot:nth-child(3) { animation-delay: .4s; }

@keyframes bounce {
  0%, 80%, 100% { transform: scale(0.7); opacity: .5; }
  40%            { transform: scale(1.0); opacity: 1;  }
}

/* ── Transitions ─────────────────────────────────────────────────────────── */
.avatar-slide-enter-active { transition: transform .35s ease, opacity .35s ease; }
.avatar-slide-leave-active { transition: transform .25s ease, opacity .25s ease; }
.avatar-slide-enter-from   { transform: translateY(30px); opacity: 0; }
.avatar-slide-leave-to     { transform: translateY(30px); opacity: 0; }

.bubble-pop-enter-active { transition: transform .2s cubic-bezier(.34,1.56,.64,1), opacity .2s ease; }
.bubble-pop-leave-active { transition: transform .15s ease, opacity .15s ease; }
.bubble-pop-enter-from   { transform: translateY(8px) scale(.95); opacity: 0; }
.bubble-pop-leave-to     { transform: translateY(4px) scale(.97); opacity: 0; }
</style>
