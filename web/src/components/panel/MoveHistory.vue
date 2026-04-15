<template>
  <div class="history-card">

    <!-- Header -->
    <div class="card-head">
      <span class="section-label">Zugfolge</span>
      <button class="copy-btn" v-tooltip.top="'PGN kopieren'" @click="copyPgn">
        <i class="pi pi-copy"></i>
      </button>
    </div>

    <!-- Move table -->
    <div class="moves-scroll" ref="scrollRef">
      <table v-if="moveRows.length" class="moves-tbl">
        <tbody>
          <tr v-for="row in moveRows" :key="row.num" class="move-row">
            <td class="move-num">{{ row.num }}</td>
            <td class="move-cell">
              <span class="move-token white-move" :class="{ 'move-hi': row.wHi }">
                {{ row.white }}
              </span>
            </td>
            <td class="move-cell">
              <span v-if="row.black" class="move-token black-move" :class="{ 'move-hi': row.bHi }">
                {{ row.black }}
              </span>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-else class="empty-msg">Noch keine Züge</p>
    </div>

    <!-- PGN string (collapsible) -->
    <div v-if="store.livePgn" class="pgn-row">
      <span class="pgn-label">PGN</span>
      <span class="pgn-text" @click="copyPgn" title="Klicken zum Kopieren">{{ store.livePgn }}</span>
    </div>

  </div>
</template>

<script setup>
import { ref, computed, watch, nextTick } from 'vue'
import { useToast }     from 'primevue/usetoast'
import { useGameStore } from '../../store/gameStore.js'

const store    = useGameStore()
const toast    = useToast()
const scrollRef = ref(null)

const moveRows = computed(() => {
  const h = store.moveHistory
  const rows = []
  for (let i = 0; i < h.length; i += 2) {
    rows.push({
      num:   Math.floor(i / 2) + 1,
      white: h[i],
      black: h[i + 1] ?? '',
      wHi:   i === h.length - 1,
      bHi:   i + 1 === h.length - 1,
    })
  }
  return rows
})

watch(moveRows, async () => {
  await nextTick()
  if (scrollRef.value) scrollRef.value.scrollTop = scrollRef.value.scrollHeight
})

async function copyPgn() {
  try {
    const pgn = await store.fetchPgn()
    await navigator.clipboard.writeText(pgn)
    toast.add({ severity: 'success', summary: 'Kopiert', detail: 'PGN in Zwischenablage', life: 2000 })
  } catch {
    try {
      await navigator.clipboard.writeText(store.livePgn)
      toast.add({ severity: 'success', summary: 'Kopiert', life: 2000 })
    } catch {
      toast.add({ severity: 'error', summary: 'Fehler', detail: 'Kopieren fehlgeschlagen', life: 3000 })
    }
  }
}
</script>

<style scoped>
.history-card {
  flex: 1 1 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  padding: 4px 0 0;
  gap: 0;
  overflow: hidden;
}

/* ── Header ───────────────────────────────────────────────────────────── */
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 4px 0 6px;
  flex-shrink: 0;
}
.section-label {
  font-size: .68rem;
  font-weight: 800;
  letter-spacing: 2px;
  text-transform: uppercase;
  color: #4a4840;
}
.copy-btn {
  background: none; border: none;
  color: #4a4840; cursor: pointer;
  font-size: .80rem; padding: 2px 4px;
  border-radius: 4px;
  transition: color .14s, background .14s;
}
.copy-btn:hover { color: #d0b870; background: rgba(255,255,255,.05); }

/* ── Move table ───────────────────────────────────────────────────────── */
.moves-scroll {
  flex: 1 1 0;
  overflow-y: auto;
  min-height: 80px;
  max-height: 280px;
}
.moves-scroll::-webkit-scrollbar { width: 3px; }
.moves-scroll::-webkit-scrollbar-thumb { background: #2a2720; border-radius: 3px; }

.moves-tbl {
  width: 100%;
  border-collapse: collapse;
  table-layout: fixed;
}

.move-row { transition: background .1s; }
.move-row:hover { background: rgba(255,255,255,.03); }

/* Move number */
.move-num {
  width: 28px;
  font-size: .72rem;
  color: #3a3830;
  text-align: right;
  padding: 3px 8px 3px 0;
  vertical-align: middle;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  user-select: none;
}

/* Move cells */
.move-cell {
  width: 50%;
  vertical-align: middle;
  padding: 2px 4px 2px 0;
}

.move-token {
  display: inline-block;
  font-family: 'Courier New', monospace;
  font-size: .82rem;
  font-weight: 600;
  padding: 3px 8px;
  border-radius: 4px;
  cursor: default;
  transition: background .1s;
  letter-spacing: .3px;
}

/* White move chip — light */
.white-move {
  color: #d8d0c4;
  background: transparent;
}
.white-move.move-hi {
  background: rgba(220,180,70,.18);
  color: #f0cc60;
}

/* Black move chip — slightly muted */
.black-move {
  color: #908880;
  background: transparent;
}
.black-move.move-hi {
  background: rgba(220,180,70,.12);
  color: #d8b850;
}

/* ── PGN strip ─────────────────────────────────────────────────────────── */
.pgn-row {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  padding: 6px 0 0;
  border-top: 1px solid #1a1816;
  flex-shrink: 0;
  margin-top: 4px;
}
.pgn-label {
  font-size: .60rem;
  font-weight: 800;
  letter-spacing: 1.5px;
  text-transform: uppercase;
  color: #3a3830;
  padding-top: 2px;
  flex-shrink: 0;
}
.pgn-text {
  font-family: 'Courier New', monospace;
  font-size: .70rem;
  color: #4a4840;
  line-height: 1.7;
  cursor: pointer;
  transition: color .15s;
  word-break: break-all;
  flex: 1;
}
.pgn-text:hover { color: #8a8070; }

/* ── Empty ─────────────────────────────────────────────────────────────── */
.empty-msg {
  font-size: .75rem;
  font-style: italic;
  color: #3a3830;
  padding: 10px 0;
  text-align: center;
}
</style>
