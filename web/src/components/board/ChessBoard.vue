<template>
  <div class="board-outer">
    <div class="board-frame">

      <!-- Top label row: corner + files + corner -->
      <div class="frame-labels-row">
        <div class="frame-corner"></div>
        <div class="frame-files">
          <span v-for="f in displayFiles" :key="f" class="frame-label">{{ f }}</span>
        </div>
        <div class="frame-corner"></div>
      </div>

      <!-- Middle: ranks + board + ranks -->
      <div class="frame-middle">
        <div class="frame-ranks">
          <span v-for="r in displayRanks" :key="r" class="frame-label">{{ r }}</span>
        </div>

        <div class="chess-board" :class="{ 'board-loading': store.loading }">
          <div
            v-for="sq in displaySquares"
            :key="sq"
            class="square"
            :class="squareClasses(sq)"
            @click="onSquareClick(sq)"
          >
            <span
              v-if="store.board[sq]"
              class="piece"
              :data-side="isWhitePiece(store.board[sq]) ? 'w' : 'b'"
            >
              {{ PIECE_UNICODE[store.board[sq]] }}
            </span>
          </div>
        </div>

        <div class="frame-ranks">
          <span v-for="r in displayRanks" :key="r" class="frame-label">{{ r }}</span>
        </div>
      </div>

      <!-- Bottom label row -->
      <div class="frame-labels-row">
        <div class="frame-corner"></div>
        <div class="frame-files">
          <span v-for="f in displayFiles" :key="f" class="frame-label">{{ f }}</span>
        </div>
        <div class="frame-corner"></div>
      </div>

    </div>

    <PromotionDialog
      v-if="promoState"
      :color="promoState.color"
      @select="onPromoSelect"
      @cancel="promoState = null"
    />
  </div>
</template>

<script setup>
import { ref, computed } from 'vue'
import { useGameStore } from '../../store/gameStore.js'
import PromotionDialog from './PromotionDialog.vue'
import { PIECE_UNICODE, isWhitePiece, boardSquares } from '../../utils/fenUtils.js'

const store = useGameStore()

// ── Board layout ───────────────────────────────────────────────────────────

const displaySquares = computed(() => boardSquares(store.flipped))

const displayFiles = computed(() => {
  const f = ['a','b','c','d','e','f','g','h']
  return store.flipped ? [...f].reverse() : f
})

const displayRanks = computed(() => {
  const r = ['8','7','6','5','4','3','2','1']
  return store.flipped ? [...r].reverse() : r
})

// ── Square classes ─────────────────────────────────────────────────────────

function squareClasses(sq) {
  const f     = 'abcdefgh'.indexOf(sq[0])
  const r     = parseInt(sq[1], 10) - 1
  const light = (f + r) % 2 !== 0
  const isHint = store.legalMoveHints.has(sq)

  return {
    'sq-light':        light,
    'sq-dark':        !light,
    'sq-selected':     store.selected === sq,
    'sq-last':         store.lastMove?.from === sq || store.lastMove?.to === sq,
    'sq-check':        store.checkedKingSquare === sq,
    'sq-piece':        !!store.board[sq],
    'sq-hint':         isHint && !store.board[sq],
    'sq-capture-hint': isHint && !!store.board[sq]
  }
}

// ── Promotion state ────────────────────────────────────────────────────────

/** @type {import('vue').Ref<{from:string,to:string,color:string}|null>} */
const promoState = ref(null)

// ── Click handler ──────────────────────────────────────────────────────────

function onSquareClick(sq) {
  if (store.isGameOver || store.loading) return

  const piece = store.board[sq]
  const isOwn = piece && (
    (store.currentSide === 'white') === isWhitePiece(piece)
  )

  if (!store.selected) {
    if (isOwn) store.selected = sq
    return
  }

  if (sq === store.selected) {
    store.clearSelection()
    return
  }

  if (isOwn) {
    store.selected = sq
    return
  }

  // Only proceed if the target is actually a legal destination
  if (!store.legalMoveHints.has(sq)) {
    store.clearSelection()
    return
  }

  const movingPiece = store.board[store.selected]
  if (movingPiece === 'P' && sq[1] === '8') {
    promoState.value = { from: store.selected, to: sq, color: 'white' }
    return
  }
  if (movingPiece === 'p' && sq[1] === '1') {
    promoState.value = { from: store.selected, to: sq, color: 'black' }
    return
  }

  const notation = store.selected + sq
  store.clearSelection()
  store.makeMove(notation)
}

function onPromoSelect(pieceCode) {
  if (!promoState.value) return
  const { from, to } = promoState.value
  promoState.value = null
  store.clearSelection()
  store.makeMove(from + to + pieceCode.toUpperCase())
}
</script>

<style scoped>
/* ── Outer container ──────────────────────────────────────────────────── */
.board-outer {
  position: relative;
  width:  min(80vh, 620px);
  height: min(80vh, 620px);
  flex-shrink: 0;
}

/* ── Wooden frame ─────────────────────────────────────────────────────── */
.board-frame {
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;

  /* Walnut wood grain */
  background:
    repeating-linear-gradient(
      94deg,
      transparent 0px, transparent 7px,
      rgba(0,0,0,.05) 7px, rgba(0,0,0,.05) 8px,
      transparent 8px, transparent 18px,
      rgba(255,190,80,.04) 18px, rgba(255,190,80,.04) 19px,
      transparent 19px, transparent 32px,
      rgba(0,0,0,.03) 32px, rgba(0,0,0,.03) 33px
    ),
    linear-gradient(160deg,
      #7a4020 0%,
      #5c2a10 20%,
      #4a200c 45%,
      #623018 65%,
      #3e1808 100%
    );

  border-radius: 5px;
  box-shadow:
    0 0 0 1px #28100400,
    inset 0 0 0 1px rgba(255,200,100,.07),
    0 6px 16px rgba(0,0,0,.55),
    0 24px 60px rgba(0,0,0,.70),
    0 48px 100px rgba(0,0,0,.40);
}

/* ── Frame labels ─────────────────────────────────────────────────────── */
.frame-labels-row {
  display: flex;
  align-items: center;
  height: 22px;
  flex-shrink: 0;
}

.frame-corner {
  width: 22px;
  flex-shrink: 0;
}

.frame-files {
  flex: 1;
  display: flex;
  justify-content: space-around;
  align-items: center;
}

.frame-middle {
  flex: 1;
  display: flex;
  align-items: stretch;
  min-height: 0;
}

.frame-ranks {
  width: 22px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  justify-content: space-around;
  align-items: center;
}

.frame-label {
  font-size: clamp(8px, 1.2vh, 11px);
  font-weight: 700;
  color: #c89a60;
  line-height: 1;
  font-family: 'Georgia', 'Times New Roman', serif;
  letter-spacing: .5px;
  text-shadow: 0 1px 2px rgba(0,0,0,.6);
  user-select: none;
}

/* ── Chess board grid ─────────────────────────────────────────────────── */
.chess-board {
  flex: 1;
  display: grid;
  grid-template-columns: repeat(8, 1fr);
  grid-template-rows:    repeat(8, 1fr);
  min-width: 0;
  min-height: 0;
  box-shadow: inset 0 0 16px rgba(0,0,0,.35);
  transition: opacity .2s;
}

.board-loading { opacity: .65; pointer-events: none; }

/* ── Squares ──────────────────────────────────────────────────────────── */
.square {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  user-select: none;
  transition: filter .08s;
}

/* Light squares — maple/beech */
.sq-light {
  background-color: #e8c98a;
  background-image:
    repeating-linear-gradient(
      88deg,
      transparent 0px, transparent 4px,
      rgba(160,100,30,.05) 4px, rgba(160,100,30,.05) 5px,
      transparent 5px, transparent 11px,
      rgba(120,70,15,.03) 11px, rgba(120,70,15,.03) 12px
    ),
    repeating-linear-gradient(
      180deg,
      transparent 0px, transparent 10px,
      rgba(140,90,20,.02) 10px, rgba(140,90,20,.02) 11px
    );
}

/* Dark squares — walnut/rosewood */
.sq-dark {
  background-color: #a06030;
  background-image:
    repeating-linear-gradient(
      86deg,
      transparent 0px, transparent 5px,
      rgba(50,20,5,.07) 5px, rgba(50,20,5,.07) 6px,
      transparent 6px, transparent 14px,
      rgba(30,10,0,.05) 14px, rgba(30,10,0,.05) 15px
    );
}

/* ── Highlights ───────────────────────────────────────────────────────── */
.sq-selected.sq-light { background-color: #a8c840; background-image: none; }
.sq-selected.sq-dark  { background-color: #88a828; background-image: none; }

.sq-last.sq-light { background-color: #d4b84a; background-image: none; }
.sq-last.sq-dark  { background-color: #b89030; background-image: none; }

.sq-check.sq-light {
  background: radial-gradient(circle at center, #e74c3c 0%, rgba(231,76,60,.15) 75%);
}
.sq-check.sq-dark {
  background: radial-gradient(circle at center, #c0392b 0%, rgba(192,57,43,.15) 75%);
}

.sq-piece { cursor: pointer; }
.square:hover.sq-piece .piece { transform: scale(1.08); }

/* ── Piece rendering ─────────────────────────────────────────────────── */
.piece {
  position: relative;
  z-index: 2;
  font-size: clamp(26px, min(7vh, 7vw), 58px);
  line-height: 1;
  transition: transform .08s;
}

/* White pieces — ivory/cream with dark outline */
.piece[data-side="w"] {
  color: #fffaee;
  filter:
    drop-shadow(-1px -1px 0px #3a1a00)
    drop-shadow( 1px -1px 0px #3a1a00)
    drop-shadow(-1px  1px 0px #3a1a00)
    drop-shadow( 1px  1px 0px #3a1a00)
    drop-shadow(0 3px 5px rgba(0,0,0,.60));
}

/* Black pieces — deep ebony with subtle rim light */
.piece[data-side="b"] {
  color: #180c02;
  filter:
    drop-shadow(0 0 1.5px rgba(255,210,140,.18))
    drop-shadow(0 3px 6px rgba(0,0,0,.95));
}

/* ── Move hints ───────────────────────────────────────────────────────── */

/* Dot on empty target squares */
.sq-hint::after {
  content: '';
  position: absolute;
  width: 30%;
  height: 30%;
  border-radius: 50%;
  background: rgba(0,0,0,.22);
  pointer-events: none;
  z-index: 4;
}

/* Ring on capturable enemy pieces — vivid crimson ring */
.sq-capture-hint::after {
  content: '';
  position: absolute;
  inset: 3%;
  border-radius: 50%;
  border: clamp(3px, 11%, 8px) solid rgba(220,35,35,.92);
  box-shadow:
    0 0 10px rgba(220,35,35,.55),
    inset 0 0 7px  rgba(220,35,35,.30);
  pointer-events: none;
  z-index: 4;
  animation: capture-ring 1.2s ease-in-out infinite;
}

@keyframes capture-ring {
  0%,100% {
    border-color: rgba(210,30,30,.88);
    box-shadow: 0 0 10px rgba(210,30,30,.50), inset 0 0 6px rgba(210,30,30,.25);
  }
  50% {
    border-color: rgba(255,70,70,1.00);
    box-shadow: 0 0 18px rgba(255,60,60,.70), inset 0 0 10px rgba(255,60,60,.40);
  }
}
</style>
