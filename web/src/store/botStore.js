/**
 * Bot Store — Pinia store for AI opponent state.
 *
 * Keeps bot mode separate from the chess game store.
 * Wires into gameStore: watches currentSide and triggers bot moves.
 */
import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { botService }    from '../services/botService.js'
import { useGameStore }  from './gameStore.js'

export const useBotStore = defineStore('bot', () => {

  // ── State ─────────────────────────────────────────────────────────────

  /** Bot mode on/off */
  const enabled       = ref(false)

  /** Currently selected bot id */
  const selectedBotId = ref(null)

  /** Full bot info: { id, name, avatar, description, difficulty } */
  const botInfo       = ref(null)

  /** Available bots fetched from the service */
  const availableBots = ref([])

  /** Whether the bot is currently computing its move */
  const isThinking    = ref(false)

  /** Current message shown in the avatar speech bubble */
  const message       = ref(null)

  /** Show the bot selector modal */
  const showSelector  = ref(false)

  /** Color the bot plays as ('black' | 'white') — always black for now */
  const botColor      = ref('black')

  /** Whether the bot service is reachable */
  const serviceOnline = ref(false)

  // ── Derived ───────────────────────────────────────────────────────────

  const isActive = computed(() => enabled.value && selectedBotId.value !== null)

  // ── Actions ───────────────────────────────────────────────────────────

  async function checkService() {
    try {
      await botService.health()
      serviceOnline.value = true
    } catch {
      serviceOnline.value = false
    }
  }

  async function loadBots() {
    try {
      availableBots.value = await botService.listBots()
    } catch {
      availableBots.value = []
    }
  }

  /** Select a bot and start bot mode. Resets game + bot message history. */
  async function selectBot(id) {
    const game = useGameStore()
    selectedBotId.value = id
    botInfo.value       = availableBots.value.find(b => b.id === id) ?? null
    enabled.value       = true
    showSelector.value  = false
    message.value       = null

    // Clear server-side message history so no phrase repeats across games
    try { await botService.resetBot(id) } catch { /* ignore if offline */ }

    await game.resetGame()

    // Opening taunt
    tauntEvent('game_start')
  }

  /** Disable bot mode */
  function disableBot() {
    enabled.value       = false
    selectedBotId.value = null
    botInfo.value       = null
    message.value       = null
    isThinking.value    = false
  }

  /**
   * Trigger the bot to make a move.
   * Called externally when it becomes the bot's turn.
   */
  async function takeTurn() {
    const game = useGameStore()
    if (!isActive.value || isThinking.value || game.isGameOver) return

    isThinking.value = true
    try {
      const fen  = game.gameState.fen
      const { move } = await botService.requestMove(selectedBotId.value, fen)

      // Small delay so it feels like the bot is "thinking"
      await _sleep(400 + Math.random() * 600)

      await game.makeMove(move)

      // Taunt based on game outcome after the move
      _tauntAfterMove(game)
    } catch (e) {
      console.error('[BotStore] takeTurn failed:', e)
    } finally {
      isThinking.value = false
    }
  }

  /** Show a message in the avatar bubble. Auto-clears after `ms`. */
  function showMessage(text, ms = 7000) {
    message.value = text
    setTimeout(() => {
      if (message.value === text) message.value = null
    }, ms)
  }

  // ── Helpers ────────────────────────────────────────────────────────────

  async function tauntEvent(event) {
    const game = useGameStore()
    if (!isActive.value || !game.gameState) return
    try {
      const { message: text } = await botService.requestTaunt(
        selectedBotId.value,
        game.gameState.fen,
        event
      )
      showMessage(text)
    } catch { /* silently ignore taunt failures */ }
  }

  function _tauntAfterMove(game) {
    const status = game.status
    if (status === 'Checkmate') { tauntEvent('checkmate_win'); return }
    if (status === 'Stalemate' || status === 'Draw') { tauntEvent('stalemate'); return }
    if (status === 'Check')     { tauntEvent('check_given'); return }
    tauntEvent('my_move')
  }

  function _sleep(ms) {
    return new Promise(r => setTimeout(r, ms))
  }

  return {
    // State
    enabled, selectedBotId, botInfo, availableBots,
    isThinking, message, showSelector, botColor, serviceOnline,
    // Derived
    isActive,
    // Actions
    checkService, loadBots, selectBot, disableBot, takeTurn, showMessage, tauntEvent,
  }
})
