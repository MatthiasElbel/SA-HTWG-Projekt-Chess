<template>
  <div class="services-page">

    <header class="svc-header">
      <RouterLink to="/" class="back-link">‹ Zurück zum Spiel</RouterLink>
      <h1 class="svc-title">Microservices API</h1>
      <p class="svc-subtitle">Alle HTTP-Schnittstellen der laufenden Services</p>
    </header>

    <div class="svc-grid">
      <div
        v-for="svc in services"
        :key="svc.port"
        class="svc-card"
      >
        <!-- Card header -->
        <div class="svc-card-head">
          <span class="svc-icon">{{ svc.icon }}</span>
          <div class="svc-card-title-block">
            <span class="svc-name">{{ svc.name }}</span>
            <span class="svc-port">:{{ svc.port }}</span>
          </div>
          <span
            class="svc-status"
            :class="{
              'status-ok':      svc.health === 'ok',
              'status-error':   svc.health === 'error',
              'status-loading': svc.health === 'loading',
            }"
          >
            {{ svc.health === 'ok' ? '● online' : svc.health === 'error' ? '● offline' : '○ …' }}
          </span>
        </div>

        <!-- Health info -->
        <p class="svc-description">{{ svc.description }}</p>
        <div v-if="svc.healthData" class="svc-health-data">
          <span v-for="(v, k) in svc.healthData" :key="k" class="health-kv">
            <span class="health-key">{{ k }}</span>
            <span class="health-val">{{ v }}</span>
          </span>
        </div>

        <!-- Endpoint list -->
        <div class="endpoint-list">
          <div
            v-for="ep in svc.endpoints"
            :key="ep.path"
            class="endpoint-row"
          >
            <span class="ep-method" :class="'method-' + ep.method.toLowerCase()">
              {{ ep.method }}
            </span>
            <code class="ep-path">{{ ep.path }}</code>
            <span class="ep-desc">{{ ep.desc }}</span>
          </div>
        </div>

        <!-- Base URL -->
        <div class="svc-base-url">
          <span class="base-url-label">Base URL</span>
          <code class="base-url-val">http://localhost:{{ svc.port }}</code>
          <span class="base-url-label">Proxy</span>
          <code class="base-url-val">{{ svc.proxy }}</code>
        </div>
      </div>
    </div>

  </div>
</template>

<script setup>
import { reactive, onMounted } from 'vue'
import { RouterLink } from 'vue-router'

const services = reactive([
  {
    name: 'Bot Service',
    icon: '🤖',
    port: 8090,
    proxy: '/bot-api',
    description: 'KI-Bots mit verschiedenen Persönlichkeiten, angetrieben von Stockfish 17 (UCI_Elo).',
    health: 'loading',
    healthData: null,
    endpoints: [
      { method: 'GET',  path: '/bots',                  desc: 'Alle verfügbaren Bots' },
      { method: 'GET',  path: '/bots/:id',               desc: 'Bot-Infos (Name, Avatar, Schwierigkeit)' },
      { method: 'POST', path: '/bots/:id/move',          desc: 'Besten Zug berechnen  · Body: { fen }' },
      { method: 'POST', path: '/bots/:id/taunt',         desc: 'Taunt-Nachricht  · Body: { event }' },
      { method: 'POST', path: '/bots/:id/reset',         desc: 'Nachrichtenverlauf zurücksetzen' },
      { method: 'GET',  path: '/health',                 desc: 'Service-Status' },
    ],
  },
  {
    name: 'Puzzle Service',
    icon: '♟',
    port: 8091,
    proxy: '/puzzle-api',
    description: 'Schachrätsel aus der Lichess-Datenbank. Tägliches Rätsel + Zufallsrätsel nach Thema/Rating.',
    health: 'loading',
    healthData: null,
    endpoints: [
      { method: 'GET',  path: '/puzzles/random',         desc: 'Zufallsrätsel  · ?theme=&minRating=&maxRating=' },
      { method: 'GET',  path: '/puzzles/daily',          desc: 'Tägliches Rätsel' },
      { method: 'GET',  path: '/puzzles/themes',         desc: 'Alle verfügbaren Themen' },
      { method: 'GET',  path: '/puzzles/:id',            desc: 'Rätsel nach ID' },
      { method: 'POST', path: '/puzzles/:id/solve',      desc: 'Lösung einreichen  · Body: { moves: [...] }' },
      { method: 'GET',  path: '/health',                 desc: 'Service-Status + Anzahl Rätsel' },
    ],
  },
  {
    name: 'Openings Service',
    icon: '♜',
    port: 8092,
    proxy: '/openings-api',
    description: '3.690 ECO-Eröffnungen aus lichess-org/chess-openings (MIT). FEN-Lookup, Suche, Baum-Explorer.',
    health: 'loading',
    healthData: null,
    endpoints: [
      { method: 'GET',  path: '/openings?fen=',          desc: 'Eröffnung zur Stellung (EPD)' },
      { method: 'GET',  path: '/openings?moves=e2e4+…',  desc: 'Eröffnung zur UCI-Zugfolge' },
      { method: 'GET',  path: '/openings/search?q=',     desc: 'Volltextsuche nach Name' },
      { method: 'GET',  path: '/openings/eco/:code',     desc: 'Alle Varianten eines ECO-Codes' },
      { method: 'GET',  path: '/openings/tree?fen=',     desc: 'Fortsetzungen aus einer Stellung' },
      { method: 'GET',  path: '/health',                 desc: 'Service-Status + Anzahl Eröffnungen' },
    ],
  },
])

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

onMounted(() => services.forEach(fetchHealth))
</script>

<style scoped>
.services-page {
  min-height: 100vh;
  background:
    radial-gradient(ellipse 65% 50% at 50% 2%, rgba(255,205,100,.07) 0%, transparent 55%),
    radial-gradient(ellipse 100% 100% at 50% 45%, #1c1509 0%, #0b0906 55%, #060504 100%);
  padding: 32px 40px;
  color: #d0c8bc;
}

/* ── Header ────────────────────────────────────────────────────────────── */
.svc-header { margin-bottom: 32px; }

.back-link {
  display: inline-block;
  font-size: .80rem;
  color: #8a7a60;
  text-decoration: none;
  margin-bottom: 12px;
  transition: color .15s;
}
.back-link:hover { color: #d0b878; }

.svc-title {
  font-size: 1.8rem;
  font-weight: 800;
  color: #e8d8b0;
  letter-spacing: -0.5px;
  margin-bottom: 6px;
}
.svc-subtitle {
  font-size: .85rem;
  color: #6a6050;
}

/* ── Grid ───────────────────────────────────────────────────────────────── */
.svc-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(340px, 1fr));
  gap: 20px;
}

/* ── Service card ───────────────────────────────────────────────────────── */
.svc-card {
  background: #161210;
  border: 1px solid #2a2520;
  border-radius: 10px;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

/* Card head */
.svc-card-head {
  display: flex;
  align-items: center;
  gap: 10px;
}
.svc-icon { font-size: 1.4rem; line-height: 1; }
.svc-card-title-block { flex: 1; display: flex; align-items: baseline; gap: 8px; }
.svc-name { font-size: 1rem; font-weight: 700; color: #e0d0b8; }
.svc-port {
  font-size: .72rem; font-family: monospace;
  background: #222018; color: #a08040;
  padding: 1px 6px; border-radius: 4px;
}

.svc-status {
  font-size: .72rem;
  font-weight: 700;
  letter-spacing: .5px;
}
.status-ok      { color: #6ec660; }
.status-error   { color: #e05050; }
.status-loading { color: #6a6050; }

/* Description */
.svc-description {
  font-size: .80rem;
  color: #7a7060;
  line-height: 1.6;
  margin: 0;
}

/* Health data */
.svc-health-data {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.health-kv {
  display: flex;
  align-items: center;
  gap: 5px;
  background: #1a1810;
  border: 1px solid #2a2618;
  border-radius: 5px;
  padding: 3px 8px;
}
.health-key { font-size: .70rem; color: #6a6050; }
.health-val { font-size: .75rem; font-weight: 700; color: #c8b880; font-family: monospace; }

/* Endpoints */
.endpoint-list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  background: #0f0d09;
  border-radius: 7px;
  border: 1px solid #1e1c18;
  overflow: hidden;
}

.endpoint-row {
  display: flex;
  align-items: baseline;
  gap: 10px;
  padding: 7px 12px;
  border-bottom: 1px solid #181614;
  transition: background .12s;
}
.endpoint-row:last-child { border-bottom: none; }
.endpoint-row:hover { background: rgba(255,255,255,.03); }

.ep-method {
  font-size: .65rem;
  font-weight: 800;
  letter-spacing: .8px;
  padding: 2px 6px;
  border-radius: 3px;
  flex-shrink: 0;
  min-width: 42px;
  text-align: center;
}
.method-get  { background: #0e2a1a; color: #50cc80; }
.method-post { background: #1a1e30; color: #6090e0; }

.ep-path {
  font-size: .72rem;
  font-family: 'Courier New', monospace;
  color: #c0b080;
  flex-shrink: 0;
  white-space: nowrap;
}

.ep-desc {
  font-size: .72rem;
  color: #5a5248;
  flex: 1;
  min-width: 0;
}

/* Base URL */
.svc-base-url {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  padding-top: 4px;
  border-top: 1px solid #1e1c18;
}
.base-url-label {
  font-size: .65rem;
  font-weight: 700;
  letter-spacing: 1px;
  text-transform: uppercase;
  color: #5a5248;
}
.base-url-val {
  font-size: .72rem;
  font-family: 'Courier New', monospace;
  color: #a09060;
  background: #1a1810;
  padding: 1px 6px;
  border-radius: 3px;
}
</style>
