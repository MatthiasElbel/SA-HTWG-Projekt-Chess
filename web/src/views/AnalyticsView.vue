<template>
  <div class="analytics-page">

    <!-- ── Header ──────────────────────────────────────────────────────────── -->
    <header class="an-header">
      <RouterLink to="/" class="back-link">‹ Zurück zum Spiel</RouterLink>
      <div class="an-title-row">
        <h1 class="an-title">
          <span class="spark-logo">⚡</span> Spark Analytics
        </h1>

        <!-- Source toggle -->
        <div class="source-toggle">
          <button
            class="toggle-btn"
            :class="{ active: source === 'dummy' }"
            @click="setSource('dummy')"
          >Dummy-Daten</button>
          <button
            class="toggle-btn"
            :class="{ active: source === 'real' }"
            @click="setSource('real')"
          >Echte Daten</button>
        </div>

        <button class="refresh-btn" :disabled="loading" @click="refresh">
          <span class="spin" :class="{ spinning: refreshing }">↻</span>
          Aktualisieren
        </button>
      </div>

      <p class="an-subtitle">
        <span v-if="source === 'dummy'">Generierte Testdaten (CSV) ·</span>
        <span v-else>Live-Daten aus Postgres ·</span>
        {{ data?.total_games ?? '—' }} Partien ·
        {{ data?.total_moves?.toLocaleString('de') ?? '—' }} Züge
      </p>

      <div v-if="data" class="an-meta">
        <span class="meta-tag source-tag" :class="'source-' + source">
          {{ source === 'dummy' ? 'Dummy' : 'Echte Daten' }}
        </span>
        <span class="meta-tag">
          Engine: <strong :class="engineClass">{{ data.engine }}</strong>
        </span>
        <span class="meta-tag">
          Stand: {{ formatDate(data.generated_at) }}
        </span>
      </div>
    </header>

    <!-- ── Loading / Error ─────────────────────────────────────────────────── -->
    <div v-if="loading && !data" class="state-box">
      <span class="spin-large spinning">↻</span>
      <p>Lade Analyse-Daten…</p>
    </div>

    <div v-else-if="error" class="state-box state-error">
      <p>⚠ {{ error }}</p>
      <button class="refresh-btn" @click="load">Erneut versuchen</button>
    </div>

    <!-- ── Empty real data hint ───────────────────────────────────────────── -->
    <div v-else-if="data && source === 'real' && data.total_games === 0" class="state-box state-hint">
      <p class="hint-icon">♟</p>
      <p>{{ data.note }}</p>
    </div>

    <!-- ── Content ─────────────────────────────────────────────────────────── -->
    <template v-else-if="data && data.total_games > 0">

      <!-- 1. Victory Distribution ─────────────────────────────────────────── -->
      <section class="an-section">
        <h2 class="section-title">Siegesverteilung</h2>
        <div v-if="data.victory_distribution.length" class="bar-list">
          <div v-for="row in data.victory_distribution" :key="row.winner" class="bar-row">
            <span class="bar-label">{{ winnerLabel(row.winner) }}</span>
            <div class="bar-track">
              <div
                class="bar-fill"
                :class="winnerBarClass(row.winner)"
                :style="{ width: row.pct + '%' }"
              ></div>
            </div>
            <span class="bar-count">{{ row.count }}</span>
            <span class="bar-pct">{{ row.pct }}%</span>
          </div>
        </div>
        <p v-else class="not-available">Keine abgeschlossenen Partien vorhanden.</p>
      </section>

      <!-- 2. Game Length Stats ─────────────────────────────────────────────── -->
      <section class="an-section">
        <h2 class="section-title">Spiellänge</h2>
        <div class="stat-grid">
          <div class="stat-box">
            <span class="stat-label">Durchschnitt</span>
            <span class="stat-value">{{ data.game_length.avg_plies }}</span>
            <span class="stat-unit">Halbzüge</span>
          </div>
          <div class="stat-box">
            <span class="stat-label">Minimum</span>
            <span class="stat-value">{{ data.game_length.min_plies }}</span>
            <span class="stat-unit">Halbzüge</span>
          </div>
          <div class="stat-box">
            <span class="stat-label">Maximum</span>
            <span class="stat-value">{{ data.game_length.max_plies }}</span>
            <span class="stat-unit">Halbzüge</span>
          </div>
          <div class="stat-box">
            <span class="stat-label">Std.-Abw.</span>
            <span class="stat-value">{{ data.game_length.stddev }}</span>
            <span class="stat-unit">± Halbzüge</span>
          </div>
        </div>
      </section>

      <!-- 3. Player Leaderboard — dummy only ──────────────────────────────── -->
      <section class="an-section" v-if="source === 'dummy'">
        <h2 class="section-title">Spieler-Rangliste</h2>
        <div class="an-table-wrap">
          <table class="an-table">
            <thead>
              <tr>
                <th>#</th><th>Spieler</th><th>Siege</th>
                <th>als Weiß</th><th>als Schwarz</th><th>Partien</th><th>Quote</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(row, i) in data.leaderboard" :key="row.player"
                  :class="{ 'row-top': i === 0 }">
                <td class="td-rank">
                  <span v-if="i === 0">🥇</span>
                  <span v-else-if="i === 1">🥈</span>
                  <span v-else-if="i === 2">🥉</span>
                  <span v-else class="rank-num">{{ i + 1 }}</span>
                </td>
                <td class="td-player">{{ row.player }}</td>
                <td class="td-num td-wins">{{ row.total_wins }}</td>
                <td class="td-num">{{ row.white_wins }}</td>
                <td class="td-num">{{ row.black_wins }}</td>
                <td class="td-num td-muted">{{ row.total_games }}</td>
                <td class="td-num">
                  <span class="win-rate-badge">{{ row.win_rate }}%</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <!-- 3b. Leaderboard unavailable hint — real only ──────────────────── -->
      <section class="an-section unavailable-section" v-else>
        <h2 class="section-title">Spieler-Rangliste</h2>
        <p class="not-available">
          ⓘ Nicht verfügbar für echte Daten — die Datenbank speichert keine Spielernamen.
        </p>
      </section>

      <!-- 4. Balance + Check Frequency — dummy only ───────────────────────── -->
      <section class="an-section two-col" v-if="source === 'dummy'">
        <div>
          <h2 class="section-title">Material-Balance nach Ergebnis</h2>
          <div class="an-table-wrap">
            <table class="an-table">
              <thead>
                <tr>
                  <th>Ergebnis</th><th>⌀ Balance</th>
                  <th>⌀ |Balance|</th><th>Max. Vorteil</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in data.balance_by_outcome" :key="row.winner">
                  <td>{{ winnerLabel(row.winner) }}</td>
                  <td class="td-num" :class="balanceClass(row.avg_balance)">
                    {{ fmtBalance(row.avg_balance) }}
                  </td>
                  <td class="td-num">{{ row.avg_abs_balance }}</td>
                  <td class="td-num">{{ row.max_decisive }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
        <div>
          <h2 class="section-title">Schach-Häufigkeit</h2>
          <div class="an-table-wrap">
            <table class="an-table">
              <thead>
                <tr>
                  <th>Ergebnis</th><th>⌀ Schachs</th>
                  <th>Max</th><th>Gesamt</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="row in data.check_frequency" :key="row.winner">
                  <td>{{ winnerLabel(row.winner) }}</td>
                  <td class="td-num">{{ row.avg_checks }}</td>
                  <td class="td-num">{{ row.max_checks }}</td>
                  <td class="td-num td-muted">{{ row.total_checks }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </section>

      <!-- 5. Top games ─────────────────────────────────────────────────────── -->
      <section class="an-section">
        <h2 class="section-title">
          {{ source === 'dummy' ? 'Highscore — entschiedenste Partien' : 'Längste Partien' }}
        </h2>
        <div class="an-table-wrap">
          <table class="an-table">
            <thead>
              <tr>
                <th>#</th>
                <th>Spiel-ID</th>
                <th v-if="source === 'dummy'">Weiß</th>
                <th v-if="source === 'dummy'">Schwarz</th>
                <th>Sieger</th>
                <th>Züge</th>
                <th v-if="source === 'dummy'">Material-Vorteil</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(row, i) in data.top_decisive_games" :key="row.game_id"
                  :class="{ 'row-top': i === 0 }">
                <td class="td-rank">{{ i + 1 }}</td>
                <td><code class="game-id">{{ row.game_id }}</code></td>
                <td v-if="source === 'dummy'">{{ row.player_white }}</td>
                <td v-if="source === 'dummy'">{{ row.player_black }}</td>
                <td>{{ winnerLabel(row.winner) }}</td>
                <td class="td-num td-muted">{{ row.total_plies }}</td>
                <td v-if="source === 'dummy'" class="td-num">
                  <span class="decisive-badge">±{{ row.decisiveness }}</span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <!-- 6. Balance Evolution — dummy only ──────────────────────────────── -->
      <section class="an-section" v-if="source === 'dummy'">
        <h2 class="section-title">Material-Balance nach Halbzug (erste 30)</h2>
        <div class="evo-chart">
          <div
            v-for="row in data.balance_evolution"
            :key="row.ply"
            class="evo-col"
            :title="`Halbzug ${row.ply}: ⌀ ${row.avg_balance}`"
          >
            <div class="evo-bar-wrap">
              <div
                v-if="row.avg_balance >= 0"
                class="evo-bar evo-bar-pos"
                :style="{ height: barHeightPct(row.avg_balance) + '%' }"
              ></div>
              <div
                v-else
                class="evo-bar evo-bar-neg"
                :style="{ height: barHeightPct(row.avg_balance) + '%' }"
              ></div>
            </div>
            <span class="evo-ply">{{ row.ply }}</span>
          </div>
        </div>
        <p class="evo-legend">
          <span class="legend-pos">▮</span> Weiß führt &nbsp;
          <span class="legend-neg">▮</span> Schwarz führt
        </p>
      </section>

    </template>
  </div>
</template>

<script setup>
import { ref, onMounted, computed } from 'vue'
import { RouterLink } from 'vue-router'

const data       = ref(null)
const loading    = ref(false)
const refreshing = ref(false)
const error      = ref(null)
const source     = ref('dummy')   // 'dummy' | 'real'

// ── Data fetching ─────────────────────────────────────────────────────────────

async function load() {
  loading.value = true
  error.value   = null
  try {
    const res = await fetch(`/spark-api/analytics?source=${source.value}`)
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    data.value = await res.json()
  } catch (e) {
    error.value = `Keine Verbindung zum Spark-Service (Port 8094). ${e.message}`
  } finally {
    loading.value = false
  }
}

async function refresh() {
  refreshing.value = true
  error.value      = null
  try {
    const res = await fetch(
      `/spark-api/analytics/refresh?source=${source.value}`,
      { method: 'POST' }
    )
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    await load()
  } catch (e) {
    error.value = `Aktualisierung fehlgeschlagen: ${e.message}`
  } finally {
    refreshing.value = false
  }
}

function setSource(s) {
  source.value = s
  data.value   = null
  load()
}

onMounted(load)

// ── Helpers ───────────────────────────────────────────────────────────────────

function winnerLabel(w) {
  return { White: 'Weiß gewinnt', Black: 'Schwarz gewinnt', Draw: 'Remis', Stalemate: 'Patt' }[w] ?? w
}

function winnerBarClass(w) {
  return { White: 'bar-white', Black: 'bar-black', Draw: 'bar-draw', Stalemate: 'bar-stalemate' }[w] ?? 'bar-draw'
}

function fmtBalance(v) { return v >= 0 ? `+${v}` : `${v}` }

function balanceClass(v) {
  if (v > 0.5)  return 'positive'
  if (v < -0.5) return 'negative'
  return ''
}

const maxEvo = computed(() => {
  if (!data.value?.balance_evolution?.length) return 10
  return Math.max(10, ...data.value.balance_evolution.map(r => Math.abs(r.avg_balance)))
})

function barHeightPct(v) {
  return Math.round((Math.abs(v) / maxEvo.value) * 100)
}

function formatDate(iso) {
  if (!iso) return '—'
  return new Date(iso).toLocaleString('de-DE', {
    day: '2-digit', month: '2-digit', year: 'numeric',
    hour: '2-digit', minute: '2-digit',
  })
}

const engineClass = computed(() => ({
  'engine-spark':    data.value?.engine === 'spark',
  'engine-pandas':   data.value?.engine === 'pandas',
  'engine-postgres': data.value?.engine === 'postgres',
}))
</script>

<style scoped>
/* ── Page shell ──────────────────────────────────────────────────────────── */
.analytics-page {
  height: 100%;
  overflow-y: auto;
  background:
    radial-gradient(ellipse 60% 40% at 50% 2%, rgba(80,140,255,.06) 0%, transparent 55%),
    radial-gradient(ellipse 100% 100% at 50% 45%, #0c0e14 0%, #080a0f 55%, #050608 100%);
  padding: 32px 40px;
  color: #c8d0e0;
}

/* ── Header ──────────────────────────────────────────────────────────────── */
.an-header { margin-bottom: 32px; }

.back-link {
  display: inline-block;
  font-size: .80rem; color: #6070a0; text-decoration: none;
  margin-bottom: 12px; transition: color .15s;
}
.back-link:hover { color: #90a8e0; }

.an-title-row { display: flex; align-items: center; gap: 12px; margin-bottom: 8px; flex-wrap: wrap; }

.an-title {
  font-size: 1.8rem; font-weight: 800; color: #d8e4f8;
  letter-spacing: -0.5px; flex: 1;
}
.spark-logo { font-size: 1.6rem; }

.an-subtitle { font-size: .85rem; color: #505870; margin-bottom: 10px; }

/* ── Source toggle ───────────────────────────────────────────────────────── */
.source-toggle {
  display: flex; border: 1px solid #1e2230; border-radius: 7px; overflow: hidden;
}
.toggle-btn {
  padding: 7px 14px; font-size: .78rem; font-weight: 700;
  background: #0e1020; color: #5060a0; border: none; cursor: pointer;
  transition: all .14s; letter-spacing: .3px;
}
.toggle-btn:first-child { border-right: 1px solid #1e2230; }
.toggle-btn.active {
  background: #1a2240; color: #a0c0f8;
}
.toggle-btn:hover:not(.active) { background: #121828; color: #7090c0; }

/* ── Meta tags ───────────────────────────────────────────────────────────── */
.an-meta { display: flex; gap: 10px; flex-wrap: wrap; }
.meta-tag {
  font-size: .72rem; color: #606880;
  background: #10121a; border: 1px solid #1e2230;
  padding: 3px 10px; border-radius: 5px;
}
.source-tag       { font-weight: 700; }
.source-dummy     { color: #8090c0; border-color: #2a3050; background: #0e1020; }
.source-real      { color: #60c0a0; border-color: #1a3828; background: #0a1410; }
.engine-spark     { color: #f8a030; }
.engine-pandas    { color: #60c0a0; }
.engine-postgres  { color: #70b0f0; }

/* ── Buttons ─────────────────────────────────────────────────────────────── */
.refresh-btn {
  display: flex; align-items: center; gap: 6px;
  background: #0e1424; border: 1px solid #2a3858;
  color: #7090d0; border-radius: 7px;
  padding: 8px 14px; font-size: .80rem; font-weight: 700;
  cursor: pointer; transition: all .14s; flex-shrink: 0;
}
.refresh-btn:hover:not(:disabled) { background: #141c30; border-color: #4060a0; color: #a0c0f8; }
.refresh-btn:disabled { opacity: .5; cursor: not-allowed; }

/* ── Spin ────────────────────────────────────────────────────────────────── */
.spin         { display: inline-block; }
.spinning     { animation: spin .8s linear infinite; }
.spin-large   { display: inline-block; font-size: 2rem; color: #4060a0; }
@keyframes spin { to { transform: rotate(360deg); } }

/* ── States ──────────────────────────────────────────────────────────────── */
.state-box {
  display: flex; flex-direction: column; align-items: center;
  gap: 16px; padding: 60px; color: #505870; font-size: .9rem; text-align: center;
}
.state-error { color: #c06060; }
.state-hint  { color: #6080a0; }
.hint-icon   { font-size: 2.5rem; }

/* ── Sections ────────────────────────────────────────────────────────────── */
.an-section {
  background: #0d0f18; border: 1px solid #1a1e2e;
  border-radius: 10px; padding: 22px 24px; margin-bottom: 20px;
}
.an-section.two-col {
  display: grid; grid-template-columns: 1fr 1fr; gap: 32px;
}
.unavailable-section { opacity: .5; }

.section-title {
  font-size: .80rem; font-weight: 700; letter-spacing: 1.4px;
  text-transform: uppercase; color: #50607a;
  border-bottom: 1px solid #181c28; padding-bottom: 8px; margin-bottom: 16px;
}
.not-available {
  font-size: .80rem; color: #404860; font-style: italic;
}

/* ── Victory bars ────────────────────────────────────────────────────────── */
.bar-list { display: flex; flex-direction: column; gap: 10px; }
.bar-row  { display: flex; align-items: center; gap: 12px; }
.bar-label {
  font-size: .78rem; color: #8090b0;
  width: 130px; flex-shrink: 0;
}
.bar-track {
  flex: 1; height: 10px;
  background: #12141e; border-radius: 5px; overflow: hidden;
}
.bar-fill { height: 100%; border-radius: 5px; transition: width .6s ease; }
.bar-white     { background: linear-gradient(90deg, #c8d8f0, #e0eeff); }
.bar-black     { background: linear-gradient(90deg, #3a4060, #505880); }
.bar-draw      { background: linear-gradient(90deg, #506080, #708090); }
.bar-stalemate { background: linear-gradient(90deg, #405060, #607080); }
.bar-count { font-size: .80rem; color: #9090a0; width: 30px; text-align: right; }
.bar-pct   { font-size: .82rem; font-weight: 700; color: #a8b8d8; width: 48px; text-align: right; }

/* ── Stat grid ───────────────────────────────────────────────────────────── */
.stat-grid {
  display: grid; grid-template-columns: repeat(4, 1fr); gap: 14px;
}
.stat-box {
  background: #10121e; border: 1px solid #1e2234;
  border-radius: 8px; padding: 16px 14px;
  display: flex; flex-direction: column; align-items: center; gap: 4px;
}
.stat-label { font-size: .68rem; letter-spacing: 1px; text-transform: uppercase; color: #4a5670; }
.stat-value { font-size: 2rem; font-weight: 800; color: #c0d4f8; line-height: 1; }
.stat-unit  { font-size: .68rem; color: #4a5670; }

/* ── Tables ──────────────────────────────────────────────────────────────── */
.an-table-wrap { overflow-x: auto; }
.an-table { width: 100%; border-collapse: collapse; font-size: .80rem; }
.an-table th {
  text-align: left; padding: 7px 12px;
  font-size: .68rem; letter-spacing: .8px; text-transform: uppercase;
  color: #404860; border-bottom: 1px solid #181c28;
}
.an-table td {
  padding: 8px 12px; border-bottom: 1px solid #12141e; color: #8898b8;
}
.an-table tr:last-child td { border-bottom: none; }
.an-table tr:hover td { background: rgba(255,255,255,.02); }
.row-top td { color: #b0c8f0; }

.td-rank   { width: 36px; text-align: center; font-size: .9rem; }
.td-player { font-weight: 700; color: #c0d0e8; }
.td-num    { text-align: right; font-variant-numeric: tabular-nums; font-family: monospace; }
.td-wins   { color: #90b8e8; font-weight: 700; }
.td-muted  { color: #4a5670; }

.win-rate-badge {
  background: #10182a; border: 1px solid #2a3858;
  border-radius: 4px; padding: 2px 7px;
  font-size: .75rem; color: #80a8e0;
}
.decisive-badge {
  background: #1a1020; border: 1px solid #3a2050;
  border-radius: 4px; padding: 2px 7px;
  font-size: .75rem; color: #c080f0; font-weight: 700;
}
.game-id {
  font-family: monospace; font-size: .75rem; color: #506080;
  background: #10121a; padding: 2px 6px; border-radius: 3px;
}
.positive { color: #80d090; }
.negative { color: #d08090; }
.rank-num { color: #404860; }

/* ── Evolution chart ─────────────────────────────────────────────────────── */
.evo-chart {
  display: flex; align-items: flex-end; gap: 4px;
  height: 120px; padding: 0 4px; margin-bottom: 8px;
}
.evo-col {
  flex: 1; display: flex; flex-direction: column;
  align-items: center; height: 100%; cursor: default;
}
.evo-bar-wrap { flex: 1; width: 100%; display: flex; align-items: flex-end; }
.evo-bar { width: 100%; border-radius: 2px 2px 0 0; transition: height .4s ease; }
.evo-bar-pos { background: linear-gradient(to top, #3060a0, #6090d0); }
.evo-bar-neg { background: linear-gradient(to top, #803050, #c06080); }
.evo-ply { font-size: .55rem; color: #303848; margin-top: 3px; text-align: center; }
.evo-legend { font-size: .72rem; color: #404860; margin-top: 4px; }
.legend-pos { color: #6090d0; }
.legend-neg { color: #c06080; }
</style>
