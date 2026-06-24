<template>
  <div class="app-shell">
    <main class="chess-layout">

      <!-- ── Board ──────────────────────────────────────────────────────── -->
      <section class="board-col">
        <ChessBoard />
      </section>

      <!-- ── Side panel ─────────────────────────────────────────────────── -->
      <aside class="side-panel">

        <!-- Sticky toolbar -->
        <div class="panel-toolbar">
          <ControlBar />
          <RouterLink to="/analytics" class="services-link" title="Spark Analytics">
            ⚡
          </RouterLink>
          <RouterLink to="/tournament" class="services-link" title="Turnierserver">
            🏆
          </RouterLink>
          <RouterLink to="/services" class="services-link" title="Microservice APIs">
            <i class="pi pi-server"></i>
          </RouterLink>
        </div>

        <!-- Tab navigation -->
        <nav class="panel-nav">
          <button
            v-for="tab in TABS"
            :key="tab.id"
            class="nav-tab"
            :class="{ active: activeTab === tab.id }"
            @click="activeTab = tab.id"
          >
            <span class="tab-icon">{{ tab.icon }}</span>
            <span class="tab-label">{{ tab.label }}</span>
          </button>
        </nav>

        <!-- ── Tab: Partie ─────────────────────────────────────────────── -->
        <div v-if="activeTab === 'game'" class="tab-content">
          <div class="panel-group">
            <PlayerBar color="black" />
            <GameStatus />
            <OpeningBadge />
            <PlayerBar color="white" />
          </div>

          <button
            class="bot-card"
            :class="{ active: botStore.isActive }"
            @click="onBotToggle"
          >
            <span class="bot-avatar-icon">{{ botStore.isActive ? (botStore.botInfo?.avatar ?? '🤖') : '🤖' }}</span>
            <div class="bot-card-info">
              <span class="bot-card-name">{{ botStore.isActive ? botStore.botInfo?.name : 'Gegen AI spielen' }}</span>
              <span class="bot-card-sub">{{ botStore.isActive ? 'Bot aktiv · Wechseln' : 'Wähle einen Gegner' }}</span>
            </div>
            <span class="bot-card-chevron">›</span>
          </button>

          <div class="panel-group panel-group--moves">
            <MoveInput />
            <MoveHistory />
          </div>
        </div>

        <!-- ── Tab: Eröffnungen ────────────────────────────────────────── -->
        <div v-else-if="activeTab === 'openings'" class="tab-content">
          <div class="panel-group panel-group--full">
            <OpeningExplorer :always-open="true" />
          </div>
        </div>

        <!-- ── Tab: Rätsel ────────────────────────────────────────────── -->
        <div v-else-if="activeTab === 'puzzles'" class="tab-content">
          <div class="panel-group panel-group--full">
            <PuzzlePanel :always-open="true" />
          </div>
        </div>

        <!-- ── Tab: Tools ─────────────────────────────────────────────── -->
        <div v-else-if="activeTab === 'tools'" class="tab-content">
          <div class="panel-group">
            <ImportExportPanel />
          </div>
        </div>

        <!-- ── Tab: Historie ──────────────────────────────────────────── -->
        <div v-else-if="activeTab === 'history'" class="tab-content">
          <GameHistory />
        </div>

      </aside>
    </main>

    <!-- ── User badge (fixed top-left) ──────────────────────────────────── -->
    <div class="user-badge" :title="`Eingeloggt als ${username}`">
      <i class="pi pi-user"></i>
      <span class="user-name">{{ username }}</span>
      <button class="logout-btn" title="Abmelden" @click="logout">
        <i class="pi pi-sign-out"></i>
      </button>
    </div>

    <BotAvatar />
    <BotSelector :visible="botStore.showSelector" @close="botStore.showSelector = false" />
    <Toast position="bottom-center" :breakpoints="{ '640px': { width: '90vw' } }" />
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted, watch } from 'vue'
import { RouterLink } from 'vue-router'
import keycloak from '../services/keycloak.js'
import Toast from 'primevue/toast'

import ChessBoard        from '../components/board/ChessBoard.vue'
import PlayerBar         from '../components/panel/PlayerBar.vue'
import GameStatus        from '../components/panel/GameStatus.vue'
import MoveInput         from '../components/panel/MoveInput.vue'
import MoveHistory       from '../components/panel/MoveHistory.vue'
import ImportExportPanel from '../components/panel/ImportExportPanel.vue'
import ControlBar        from '../components/panel/ControlBar.vue'
import OpeningBadge      from '../components/panel/OpeningBadge.vue'
import PuzzlePanel       from '../components/panel/PuzzlePanel.vue'
import OpeningExplorer   from '../components/panel/OpeningExplorer.vue'
import BotAvatar         from '../components/bot/BotAvatar.vue'
import BotSelector       from '../components/bot/BotSelector.vue'
import GameHistory       from '../components/panel/GameHistory.vue'

import { useGameStore } from '../store/gameStore.js'
import { useBotStore }  from '../store/botStore.js'

const store    = useGameStore()
const botStore = useBotStore()

// ── Keycloak user ──────────────────────────────────────────────────────────

const username = computed(() => keycloak.tokenParsed?.preferred_username ?? '?')
const logout   = () => keycloak.logout({ redirectUri: globalThis.location.origin })

// ── Side-panel tabs ────────────────────────────────────────────────────────

const activeTab = ref('game')

const TABS = [
  { id: 'game',     icon: '♟', label: 'Partie'      },
  { id: 'openings', icon: '♜', label: 'Eröffnungen' },
  { id: 'puzzles',  icon: '★', label: 'Rätsel'      },
  { id: 'tools',    icon: '⚙', label: 'Tools'       },
  { id: 'history',  icon: '◷', label: 'Historie'    },
]

// ── Keyboard shortcuts ─────────────────────────────────────────────────────

function onKeyDown(e) {
  if (e.key === 'Escape') { store.clearSelection(); store.clearError(); return }
  if ((e.ctrlKey || e.metaKey) && e.key === 'z') {
    e.preventDefault(); store.undoMove(); return
  }
  if ((e.ctrlKey || e.metaKey) && (e.key === 'y' || (e.shiftKey && e.key === 'z'))) {
    e.preventDefault(); store.redoMove(); return
  }
  if (e.altKey && e.key === 'r') { e.preventDefault(); store.resetGame() }
  if ((e.ctrlKey || e.metaKey) && e.key === 's') { e.preventDefault(); store.saveGame() }
}

// ── Bot turn trigger ───────────────────────────────────────────────────────

watch(() => store.currentSide, (side) => {
  if (botStore.isActive && side === botStore.botColor && !store.isGameOver && !botStore.isThinking)
    botStore.takeTurn()
})

watch(() => store.status, (status) => {
  if (!botStore.isActive) return
  if (status === 'Checkmate') {
    botStore.tauntEvent(store.currentSide === botStore.botColor ? 'checkmate_loss' : 'checkmate_win')
  } else if (status === 'Check' && store.currentSide === botStore.botColor) {
    botStore.tauntEvent('in_check')
  }
})

function onBotToggle() { botStore.showSelector = true }

onMounted(async () => {
  globalThis.addEventListener('keydown', onKeyDown)
  await store.fetchState()
  botStore.checkService()
  botStore.loadBots()
})
onUnmounted(() => globalThis.removeEventListener('keydown', onKeyDown))
</script>

<style scoped>
/* ── Shell ────────────────────────────────────────────────────────────── */
.app-shell {
  width: 100%;
  height: 100%;
  display: flex;
}

.chess-layout {
  display: flex;
  flex: 1;
  height: 100vh;
  overflow: hidden;
}

/* ── Board column ─────────────────────────────────────────────────────── */
.board-col {
  flex: 1 1 auto;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  min-width: 0;
  position: relative;
  overflow: hidden;
  background:
    radial-gradient(ellipse 65% 50% at 50%  2%, rgba(255,205,100,.09) 0%, transparent 55%),
    radial-gradient(ellipse 50% 28% at 50% 72%, rgba(180,130,50,.07)  0%, transparent 60%),
    radial-gradient(ellipse 28% 100% at   0% 50%, rgba(0,0,0,.50) 0%, transparent 60%),
    radial-gradient(ellipse 28% 100% at 100% 50%, rgba(0,0,0,.50) 0%, transparent 60%),
    radial-gradient(ellipse 80% 80% at  0%   0%, rgba(0,0,0,.35)  0%, transparent 55%),
    radial-gradient(ellipse 80% 80% at 100%  0%, rgba(0,0,0,.35)  0%, transparent 55%),
    radial-gradient(ellipse 80% 80% at  0% 100%, rgba(0,0,0,.45)  0%, transparent 55%),
    radial-gradient(ellipse 80% 80% at 100% 100%, rgba(0,0,0,.45) 0%, transparent 55%),
    radial-gradient(ellipse 100% 100% at 50% 45%, #1c1509 0%, #0b0906 55%, #060504 100%);
}

/* ── Side panel ───────────────────────────────────────────────────────── */
.side-panel {
  flex: 0 0 300px;
  width: 300px;
  display: flex;
  flex-direction: column;
  height: 100vh;
  overflow: hidden;
  background: #111009;
  border-left: 1px solid #252220;
}

/* ── Toolbar ──────────────────────────────────────────────────────────── */
.panel-toolbar {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 12px;
  background: #0e0c0a;
  border-bottom: 1px solid #1e1c18;
  flex-shrink: 0;
}

.services-link {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  border: 1px solid #2e2a26;
  border-radius: 6px;
  background: #1a1814;
  color: #9a9080;
  text-decoration: none;
  font-size: .85rem;
  flex-shrink: 0;
  transition: all .14s;
}
.services-link:hover { background: #252018; color: #d0b870; border-color: #4a4030; }

.user-badge {
  position: fixed;
  top: 12px;
  left: 12px;
  z-index: 100;
  display: flex;
  align-items: center;
  gap: 5px;
  padding: 0 10px;
  height: 32px;
  border: 1px solid #3a3530;
  border-radius: 8px;
  background: rgba(20, 17, 12, 0.85);
  backdrop-filter: blur(6px);
  color: #c0b090;
  font-size: .80rem;
}
.user-name { max-width: 90px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.logout-btn {
  background: none;
  border: none;
  color: #c0b090;
  cursor: pointer;
  padding: 0;
  display: flex;
  align-items: center;
  font-size: .8rem;
}
.logout-btn:hover { color: #d0b870; }

/* ── Tab navigation ───────────────────────────────────────────────────── */
.panel-nav {
  display: flex;
  background: #0e0c0a;
  border-bottom: 1px solid #1e1c18;
  flex-shrink: 0;
}

.nav-tab {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 8px 4px;
  background: none;
  border: none;
  border-bottom: 2px solid transparent;
  cursor: pointer;
  color: #7a7268;
  transition: color .14s, border-color .14s, background .14s;
}
.nav-tab:hover { color: #a09080; background: rgba(255,255,255,.02); }
.nav-tab.active {
  color: #d0b870;
  border-bottom-color: #c0a050;
  background: rgba(200,160,50,.06);
}

.tab-icon  { font-size: .95rem; line-height: 1; }
.tab-label { font-size: .60rem; font-weight: 700; letter-spacing: .6px; text-transform: uppercase; }

/* ── Tab content ──────────────────────────────────────────────────────── */
.tab-content {
  flex: 1;
  overflow-y: auto;
  overflow-x: hidden;
  display: flex;
  flex-direction: column;
}
.tab-content::-webkit-scrollbar { width: 3px; }
.tab-content::-webkit-scrollbar-thumb { background: #2a2722; border-radius: 3px; }

/* ── Groups ───────────────────────────────────────────────────────────── */
.panel-group {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 10px 12px;
  border-bottom: 1px solid #1a1816;
}
.panel-group--moves { flex: 1; min-height: 0; }
.panel-group--full  { flex: 1; min-height: 0; padding: 0; border-bottom: none; }

/* ── Bot card ─────────────────────────────────────────────────────────── */
.bot-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  background: transparent;
  border: none;
  border-bottom: 1px solid #1a1816;
  cursor: pointer;
  width: 100%;
  text-align: left;
  transition: background .15s;
  flex-shrink: 0;
}
.bot-card:hover  { background: rgba(255,255,255,.03); }
.bot-card.active { background: rgba(100,180,60,.05); }
.bot-card.active:hover { background: rgba(100,180,60,.09); }

.bot-avatar-icon { font-size: 1.5rem; line-height: 1; flex-shrink: 0; }
.bot-card-info   { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.bot-card-name   {
  font-size: .82rem; font-weight: 700; color: #d0c8be;
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.bot-card.active .bot-card-name { color: #a8d870; }
.bot-card-sub    { font-size: .72rem; color: #6a6058; }
.bot-card.active .bot-card-sub { color: #7aaa50; }
.bot-card-chevron { font-size: 1.2rem; color: #3a3530; flex-shrink: 0; transition: color .15s; }
.bot-card:hover .bot-card-chevron { color: #8a8078; }

/* ── Responsive ───────────────────────────────────────────────────────── */
@media (max-width: 820px) {
  .chess-layout { flex-direction: column; overflow: auto; height: auto; }
  .board-col    { height: auto; padding: 16px; }
  .side-panel   { flex: none; width: 100%; height: auto; max-height: 80vh; border-left: none; border-top: 1px solid #252220; }
}
</style>
