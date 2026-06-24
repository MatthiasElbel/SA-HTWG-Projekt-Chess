import http from 'k6/http';
import { check, sleep } from 'k6';
import { Trend, Rate } from 'k6/metrics';

// ── Custom metrics ───────────────────────────────────────────────────────────
const gameStateDuration = new Trend('game_state_duration', true);
const moveDuration      = new Trend('move_duration',       true);
const crudDuration      = new Trend('crud_duration',       true);
const errorRate         = new Rate('errors');

// ── Thresholds: p95 < 200ms, error rate < 1% ────────────────────────────────
export const options = {
  stages: [
    { duration: '30s', target: 20 },  // ramp up
    { duration: '1m',  target: 20 },  // steady state
    { duration: '10s', target: 0  },  // ramp down
  ],
  thresholds: {
    http_req_duration:   ['p(95)<200'],
    http_req_failed:     ['rate<0.01'],
    game_state_duration: ['p(95)<100'],
    crud_duration:       ['p(95)<200'],
  },
};

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const headers = { 'Content-Type': 'application/json' };

// ── Scenario A: poll game state (read-heavy) ─────────────────────────────────
function pollGameState() {
  const res = http.get(`${BASE}/api/game/state`);
  gameStateDuration.add(res.timings.duration);
  const ok = check(res, {
    'state 200': r => r.status === 200,
    'has fen':   r => JSON.parse(r.body).fen !== undefined,
  });
  errorRate.add(!ok);
}

// ── Scenario B: CRUD game records ────────────────────────────────────────────
function crudGameRecords() {
  // CREATE
  const createRes = http.post(
    `${BASE}/api/games`,
    JSON.stringify({
      fen:    'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1',
      moves:  [],
      status: 'InProgress',
    }),
    { headers }
  );
  crudDuration.add(createRes.timings.duration);
  const created = check(createRes, { 'create 201': r => r.status === 201 });
  errorRate.add(!created);
  if (!created) return;

  const record = JSON.parse(createRes.body);
  const id = record.id;

  // READ by id
  const getRes = http.get(`${BASE}/api/games/${id}`);
  crudDuration.add(getRes.timings.duration);
  const got = check(getRes, {
    'get 200':   r => r.status === 200,
    'correct id': r => JSON.parse(r.body).id === id,
  });
  errorRate.add(!got);

  // LIST all
  const listRes = http.get(`${BASE}/api/games`);
  crudDuration.add(listRes.timings.duration);
  check(listRes, { 'list 200': r => r.status === 200 });

  // DELETE
  const delRes = http.del(`${BASE}/api/games/${id}`);
  crudDuration.add(delRes.timings.duration);
  const deleted = check(delRes, { 'delete 204': r => r.status === 204 });
  errorRate.add(!deleted);
}

// ── Main VU loop ─────────────────────────────────────────────────────────────
export default function () {
  const scenario = Math.random() < 0.7 ? 'state' : 'crud';
  if (scenario === 'state') {
    pollGameState();
  } else {
    crudGameRecords();
  }
  sleep(0.1);
}
