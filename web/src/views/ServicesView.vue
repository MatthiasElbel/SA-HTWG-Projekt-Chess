<template>
  <div class="services-page">

    <header class="svc-header">
      <RouterLink to="/" class="back-link">‹ Zurück zum Spiel</RouterLink>
      <div class="svc-title-row">
        <h1 class="svc-title">Microservices &amp; Datenbanken</h1>
        <RouterLink to="/analytics" class="analytics-link">
          ⚡ Spark Analytics
        </RouterLink>
      </div>
      <p class="svc-subtitle">Alle HTTP-Schnittstellen und Datenbank-Backends der laufenden Services</p>
    </header>

    <!-- ── Microservices ─────────────────────────────────────────────────── -->
    <h2 class="section-title">Microservices</h2>
    <div class="svc-grid">
      <div v-for="svc in services" :key="svc.port" class="svc-card">

        <div class="svc-card-head">
          <span class="svc-icon">{{ svc.icon }}</span>
          <div class="svc-card-title-block">
            <span class="svc-name">{{ svc.name }}</span>
            <span class="svc-port">:{{ svc.port }}</span>
          </div>
          <span class="svc-status" :class="statusClass(svc.health)">
            {{ statusLabel(svc.health) }}
          </span>
        </div>

        <p class="svc-description">{{ svc.description }}</p>

        <div v-if="svc.healthData" class="svc-health-data">
          <span v-for="(v, k) in svc.healthData" :key="k" class="health-kv">
            <span class="health-key">{{ k }}</span>
            <span class="health-val">{{ v }}</span>
          </span>
        </div>

        <div class="endpoint-list">
          <div v-for="ep in svc.endpoints" :key="ep.path" class="endpoint-row">
            <span class="ep-method" :class="'method-' + ep.method.toLowerCase()">
              {{ ep.method }}
            </span>
            <code class="ep-path">{{ ep.path }}</code>
            <span class="ep-desc">{{ ep.desc }}</span>
          </div>
        </div>

        <div class="svc-base-url">
          <span class="base-url-label">Base URL</span>
          <code class="base-url-val">http://localhost:{{ svc.port }}</code>
          <span class="base-url-label">Proxy</span>
          <code class="base-url-val">{{ svc.proxy }}</code>
        </div>
      </div>
    </div>

    <!-- ── Datenbanken ───────────────────────────────────────────────────── -->
    <h2 class="section-title" style="margin-top: 40px">Datenbanken</h2>
    <p class="svc-subtitle" style="margin-bottom: 20px">
      Aktives Backend: <code class="base-url-val">DB_TYPE={{ activeDb }}</code>
      &nbsp;—&nbsp; wechselbar per Env-Variable beim Start
    </p>
    <div class="svc-grid">
      <div v-for="db in databases" :key="db.id" class="svc-card db-card"
           :class="{ 'db-card-active': db.id === activeDb }">

        <div class="svc-card-head">
          <span class="svc-icon">{{ db.icon }}</span>
          <div class="svc-card-title-block">
            <span class="svc-name">{{ db.name }}</span>
            <span class="svc-port db-type-badge">{{ db.type }}</span>
          </div>
          <span class="svc-status" :class="statusClass(db.health)">
            {{ statusLabel(db.health) }}
          </span>
        </div>

        <!-- Active badge -->
        <div v-if="db.id === activeDb" class="active-badge">● Aktives Backend</div>

        <p class="svc-description">{{ db.description }}</p>

        <!-- Connection info -->
        <div class="conn-info">
          <div v-for="row in db.connInfo" :key="row.label" class="conn-row">
            <span class="conn-label">{{ row.label }}</span>
            <code class="conn-val">{{ row.value }}</code>
          </div>
        </div>

        <!-- Web UI button -->
        <a
          :href="db.uiUrl"
          target="_blank"
          rel="noopener"
          class="ui-button"
          :class="{ 'ui-button-disabled': db.health !== 'ok' }"
          @click.prevent="openUi(db)"
        >
          <span class="ui-button-icon">{{ db.uiIcon }}</span>
          {{ db.uiLabel }}
          <span class="ui-button-arrow">↗</span>
        </a>

        <div class="svc-base-url">
          <span class="base-url-label">Web UI</span>
          <code class="base-url-val">{{ db.uiUrl }}</code>
        </div>
      </div>
    </div>

  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import { RouterLink } from 'vue-router'

// ── Active DB backend (read from meta tag injected by server, fallback to env) ──
const activeDb = ref(
  document.querySelector('meta[name="db-type"]')?.content ?? 'slick'
)

// Fetch active DB type from the REST API health endpoint
async function fetchActiveDb() {
  try {
    const res = await fetch('/api/game/state')
    if (res.ok) activeDb.value = res.headers.get('X-DB-Type') ?? activeDb.value
  } catch { /* fallback to default */ }
}

// ── Microservices ────────────────────────────────────────────────────────────
const services = reactive([
  {
    name: 'Bot Service', icon: '🤖', port: 8090, proxy: '/bot-api',
    description: 'KI-Bots mit verschiedenen Persönlichkeiten, angetrieben von Stockfish 17 (UCI_Elo).',
    health: 'loading', healthData: null,
    endpoints: [
      { method: 'GET',  path: '/bots',             desc: 'Alle verfügbaren Bots' },
      { method: 'GET',  path: '/bots/:id',          desc: 'Bot-Infos' },
      { method: 'POST', path: '/bots/:id/move',     desc: 'Besten Zug berechnen · Body: { fen }' },
      { method: 'POST', path: '/bots/:id/taunt',    desc: 'Taunt-Nachricht · Body: { event }' },
      { method: 'GET',  path: '/health',            desc: 'Service-Status' },
    ],
  },
  {
    name: 'Puzzle Service', icon: '♟', port: 8091, proxy: '/puzzle-api',
    description: 'Schachrätsel aus der Lichess-Datenbank. Tägliches Rätsel + Zufallsrätsel nach Thema/Rating.',
    health: 'loading', healthData: null,
    endpoints: [
      { method: 'GET',  path: '/puzzles/random',    desc: 'Zufallsrätsel · ?theme=&minRating=' },
      { method: 'GET',  path: '/puzzles/daily',     desc: 'Tägliches Rätsel' },
      { method: 'GET',  path: '/puzzles/themes',    desc: 'Alle Themen' },
      { method: 'POST', path: '/puzzles/:id/solve', desc: 'Lösung einreichen' },
      { method: 'GET',  path: '/health',            desc: 'Service-Status + Anzahl Rätsel' },
    ],
  },
  {
    name: 'Openings Service', icon: '♜', port: 8092, proxy: '/openings-api',
    description: '3.690 ECO-Eröffnungen aus lichess-org/chess-openings (MIT). FEN-Lookup, Suche, Baum-Explorer.',
    health: 'loading', healthData: null,
    endpoints: [
      { method: 'GET',  path: '/openings?fen=',        desc: 'Eröffnung zur Stellung (EPD)' },
      { method: 'GET',  path: '/openings/search?q=',   desc: 'Volltextsuche nach Name' },
      { method: 'GET',  path: '/openings/eco/:code',   desc: 'Alle Varianten eines ECO-Codes' },
      { method: 'GET',  path: '/openings/tree?fen=',   desc: 'Fortsetzungen aus einer Stellung' },
      { method: 'GET',  path: '/health',               desc: 'Service-Status + Anzahl Eröffnungen' },
    ],
  },
  {
    name: 'Dashboard Service', icon: '♛', port: 8093, proxy: '/dashboard-api',
    description: 'Test- & Coverage-Dashboard. Echtzeit-HTML-Report aus JUnit-XML und scoverage-Daten.',
    health: 'loading', healthData: null,
    endpoints: [
      { method: 'GET',  path: '/',              desc: 'Dashboard-HTML (live generiert)' },
      { method: 'GET',  path: '/api/data',      desc: 'JSON-Payload (Tests + Coverage + Backlog)' },
      { method: 'POST', path: '/api/refresh',   desc: 'Dashboard neu generieren' },
      { method: 'GET',  path: '/health',        desc: 'Service-Status + Tests + Coverage' },
    ],
  },
])

// ── Databases ─────────────────────────────────────────────────────────────────
const databases = reactive([
  {
    id: 'slick',
    name: 'H2 (Slick)',
    icon: '🗄',
    type: 'In-Memory',
    description: 'Relationale In-Memory-DB, verwaltet über das Slick ORM. Ideal für lokale Entwicklung — kein externer Container nötig. Daten leben im JVM-Prozess.',
    health: 'loading',
    uiUrl: 'http://localhost:8079',
    uiLabel: 'H2 Console öffnen',
    uiIcon: '🖥',
    connInfo: [
      { label: 'JDBC URL', value: 'jdbc:h2:mem:chess' },
      { label: 'User',     value: '(leer)' },
      { label: 'Port',     value: '8079' },
    ],
  },
  {
    id: 'mongo',
    name: 'MongoDB',
    icon: '🍃',
    type: 'NoSQL',
    description: 'Dokumentenorientierte Datenbank via MongoDB Scala Reactive Driver. Jedes Spiel ist ein BSON-Dokument in der Collection "games".',
    health: 'loading',
    uiUrl: 'http://localhost:8081',
    uiLabel: 'Mongo Express öffnen',
    uiIcon: '🌿',
    connInfo: [
      { label: 'URI',      value: 'mongodb://localhost:27017' },
      { label: 'Database', value: 'chess' },
      { label: 'Port',     value: '8081' },
    ],
  },
  {
    id: 'postgres',
    name: 'PostgreSQL',
    icon: '🐘',
    type: 'SQL',
    description: 'Relationale Datenbank über Doobie (funktionaler JDBC-Wrapper). Tabelle "game_records" wird beim ersten Start automatisch angelegt.',
    health: 'loading',
    uiUrl: 'http://localhost:8082',
    uiLabel: 'Adminer öffnen',
    uiIcon: '🔵',
    connInfo: [
      { label: 'Host',     value: 'localhost:5432' },
      { label: 'Database', value: 'chess' },
      { label: 'User',     value: 'chess' },
      { label: 'Port',     value: '8082' },
    ],
  },
])

// ── Health helpers ────────────────────────────────────────────────────────────
function statusClass(h) {
  return { 'status-ok': h === 'ok', 'status-error': h === 'error', 'status-loading': h === 'loading' }
}
function statusLabel(h) {
  if (h === 'ok') return '● online'
  if (h === 'error') return '● offline'
  return '○ …'
}

async function fetchHealth(svc) {
  try {
    const res = await fetch(`http://localhost:${svc.port}/health`)
    if (res.ok) {
      const data = await res.json()
      svc.health = 'ok'
      const { status, ...rest } = data
      svc.healthData = Object.keys(rest).length ? rest : null
    } else {
      svc.health = 'error'
    }
  } catch {
    svc.health = 'error'
  }
}

async function fetchDbHealth(db) {
  try {
    // no-cors: just checks reachability, ignores CORS errors
    await fetch(db.uiUrl, { mode: 'no-cors' })
    db.health = 'ok'
  } catch {
    db.health = 'error'
  }
}

function openUi(db) {
  window.open(db.uiUrl, '_blank', 'noopener')
}

onMounted(() => {
  services.forEach(fetchHealth)
  databases.forEach(fetchDbHealth)
  fetchActiveDb()
})
</script>

<style scoped>
.services-page {
  height: 100%;
  overflow-y: auto;
  background:
    radial-gradient(ellipse 65% 50% at 50% 2%, rgba(255,205,100,.07) 0%, transparent 55%),
    radial-gradient(ellipse 100% 100% at 50% 45%, #1c1509 0%, #0b0906 55%, #060504 100%);
  padding: 32px 40px;
  color: #d0c8bc;
}

/* ── Header ─────────────────────────────────────────────────────────────── */
.svc-header { margin-bottom: 24px; }

.back-link {
  display: inline-block;
  font-size: .80rem; color: #8a7a60; text-decoration: none;
  margin-bottom: 12px; transition: color .15s;
}
.back-link:hover { color: #d0b878; }

.svc-title-row { display: flex; align-items: center; gap: 16px; margin-bottom: 6px; }

.analytics-link {
  font-size: .80rem; font-weight: 700;
  color: #c0b060; text-decoration: none;
  background: #1e1c08; border: 1px solid #3a3610;
  padding: 5px 12px; border-radius: 6px;
  transition: all .14s; flex-shrink: 0;
}
.analytics-link:hover { background: #282610; border-color: #5a5418; color: #e0d070; }

.svc-title {
  font-size: 1.8rem; font-weight: 800; color: #e8d8b0;
  letter-spacing: -0.5px; flex: 1;
}
.svc-subtitle { font-size: .85rem; color: #6a6050; }

/* ── Section title ───────────────────────────────────────────────────────── */
.section-title {
  font-size: 1rem; font-weight: 700; letter-spacing: 1.5px;
  text-transform: uppercase; color: #7a6a48;
  border-bottom: 1px solid #2a2520;
  padding-bottom: 8px; margin-bottom: 16px;
}

/* ── Grid ────────────────────────────────────────────────────────────────── */
.svc-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(340px, 1fr));
  gap: 20px;
}

/* ── Service card ────────────────────────────────────────────────────────── */
.svc-card {
  background: #161210;
  border: 1px solid #2a2520;
  border-radius: 10px;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

/* DB card variants */
.db-card { border-color: #252220; }
.db-card-active {
  border-color: #5a4820;
  box-shadow: 0 0 0 1px #5a4820, inset 0 0 20px rgba(200,160,60,.04);
}

/* Active badge */
.active-badge {
  font-size: .70rem; font-weight: 700; letter-spacing: .8px;
  color: #e8c060; background: #2a2010;
  border: 1px solid #5a4020;
  border-radius: 5px; padding: 3px 8px;
  align-self: flex-start;
}

/* Card head */
.svc-card-head { display: flex; align-items: center; gap: 10px; }
.svc-icon { font-size: 1.4rem; line-height: 1; }
.svc-card-title-block { flex: 1; display: flex; align-items: baseline; gap: 8px; }
.svc-name { font-size: 1rem; font-weight: 700; color: #e0d0b8; }
.svc-port {
  font-size: .72rem; font-family: monospace;
  background: #222018; color: #c8a04a;
  padding: 1px 6px; border-radius: 4px;
}
.db-type-badge {
  background: #1a1e28; color: #6090c0;
}

.svc-status { font-size: .72rem; font-weight: 700; letter-spacing: .5px; }
.status-ok      { color: #6ec660; }
.status-error   { color: #e05050; }
.status-loading { color: #6a6050; }

/* Description */
.svc-description { font-size: .80rem; color: #7a7060; line-height: 1.6; margin: 0; }

/* Health data */
.svc-health-data { display: flex; flex-wrap: wrap; gap: 8px; }
.health-kv {
  display: flex; align-items: center; gap: 5px;
  background: #1a1810; border: 1px solid #2a2618;
  border-radius: 5px; padding: 3px 8px;
}
.health-key { font-size: .70rem; color: #6a6050; }
.health-val { font-size: .75rem; font-weight: 700; color: #c8b880; font-family: monospace; }

/* Endpoints */
.endpoint-list {
  display: flex; flex-direction: column; gap: 2px;
  background: #0f0d09; border-radius: 7px;
  border: 1px solid #1e1c18; overflow: hidden;
}
.endpoint-row {
  display: flex; align-items: baseline; gap: 10px;
  padding: 7px 12px; border-bottom: 1px solid #181614;
  transition: background .12s;
}
.endpoint-row:last-child { border-bottom: none; }
.endpoint-row:hover { background: rgba(255,255,255,.03); }

.ep-method {
  font-size: .65rem; font-weight: 800; letter-spacing: .8px;
  padding: 2px 6px; border-radius: 3px;
  flex-shrink: 0; min-width: 42px; text-align: center;
}
.method-get    { background: #0e2a1a; color: #50cc80; }
.method-post   { background: #1a1e30; color: #6090e0; }
.method-put    { background: #2a1e10; color: #e0a050; }
.method-delete { background: #2a1010; color: #e05060; }

.ep-path {
  font-size: .72rem; font-family: 'Courier New', monospace;
  color: #c0b080; flex-shrink: 0; white-space: nowrap;
}
.ep-desc { font-size: .72rem; color: #5a5248; flex: 1; min-width: 0; }

/* Connection info */
.conn-info {
  display: flex; flex-direction: column; gap: 4px;
  background: #0f0d09; border-radius: 7px;
  border: 1px solid #1e1c18; padding: 10px 14px;
}
.conn-row { display: flex; align-items: center; gap: 10px; }
.conn-label {
  font-size: .65rem; font-weight: 700; letter-spacing: .8px;
  text-transform: uppercase; color: #5a5248;
  width: 70px; flex-shrink: 0;
}
.conn-val {
  font-size: .75rem; font-family: 'Courier New', monospace;
  color: #a0b0c8;
}

/* Web UI Button */
.ui-button {
  display: flex; align-items: center; gap: 8px;
  justify-content: center;
  background: linear-gradient(135deg, #1e2a1a, #162014);
  border: 1px solid #3a5030;
  color: #70c880;
  border-radius: 8px;
  padding: 10px 16px;
  font-size: .82rem; font-weight: 700;
  text-decoration: none;
  cursor: pointer;
  transition: background .15s, border-color .15s, color .15s;
  letter-spacing: .3px;
}
.ui-button:hover {
  background: linear-gradient(135deg, #263620, #1c2a1a);
  border-color: #508040;
  color: #90e0a0;
}
.ui-button-disabled {
  background: #141210;
  border-color: #2a2520;
  color: #9a8e80;
  cursor: not-allowed;
  pointer-events: none;
}
.ui-button-icon { font-size: 1rem; }
.ui-button-arrow { margin-left: auto; font-size: .85rem; opacity: .6; }

/* Base URL */
.svc-base-url {
  display: flex; flex-wrap: wrap; align-items: center;
  gap: 6px; padding-top: 4px; border-top: 1px solid #1e1c18;
}
.base-url-label {
  font-size: .65rem; font-weight: 700; letter-spacing: 1px;
  text-transform: uppercase; color: #5a5248;
}
.base-url-val {
  font-size: .72rem; font-family: 'Courier New', monospace;
  color: #a09060; background: #1a1810;
  padding: 1px 6px; border-radius: 3px;
}
</style>
