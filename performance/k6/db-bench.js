/**
 * DB backend comparison: run once per backend with DB_TYPE env var.
 *
 *   k6 run -e DB_TYPE=slick    performance/k6/db-bench.js
 *   k6 run -e DB_TYPE=mongo    performance/k6/db-bench.js
 *   k6 run -e DB_TYPE=postgres performance/k6/db-bench.js
 *
 * Expected p95: H2/Slick < 5ms, PostgreSQL < 20ms, MongoDB < 25ms
 */
import http from 'k6/http';
import { check } from 'k6';
import { Trend, Rate } from 'k6/metrics';

const writeDuration = new Trend('db_write_duration', true);
const readDuration  = new Trend('db_read_duration',  true);
const errorRate     = new Rate('errors');

export const options = {
  vus:      10,
  duration: '30s',
  thresholds: {
    db_write_duration: ['p(95)<200'],
    db_read_duration:  ['p(95)<100'],
    errors:            ['rate<0.01'],
  },
};

const BASE    = __ENV.BASE_URL  || 'http://localhost:8080';
const DB_TYPE = __ENV.DB_TYPE   || 'slick';
const headers = { 'Content-Type': 'application/json' };

const INITIAL_FEN = 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1';

export default function () {
  // WRITE
  const createRes = http.post(
    `${BASE}/api/games`,
    JSON.stringify({ fen: INITIAL_FEN, moves: [], status: 'InProgress' }),
    { headers, tags: { db: DB_TYPE } }
  );
  writeDuration.add(createRes.timings.duration);
  const created = check(createRes, { 'create 201': r => r.status === 201 });
  errorRate.add(!created);
  if (!created) return;

  const id = JSON.parse(createRes.body).id;

  // READ single
  const getRes = http.get(`${BASE}/api/games/${id}`, { tags: { db: DB_TYPE } });
  readDuration.add(getRes.timings.duration);
  errorRate.add(!check(getRes, { 'get 200': r => r.status === 200 }));

  // READ all
  const listRes = http.get(`${BASE}/api/games`, { tags: { db: DB_TYPE } });
  readDuration.add(listRes.timings.duration);
  errorRate.add(!check(listRes, { 'list 200': r => r.status === 200 }));

  // DELETE (cleanup)
  http.del(`${BASE}/api/games/${id}`, null, { tags: { db: DB_TYPE } });
}
