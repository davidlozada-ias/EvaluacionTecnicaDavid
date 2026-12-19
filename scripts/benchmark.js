import { performance } from "node:perf_hooks";
import { randomUUID } from "node:crypto";

const BASE = "http://127.0.0.1:8080";

async function request(path, method = "GET", body, headers = {}) {
  const response = await fetch(BASE + path, {
    method,
    headers: {
      "X-Cliente-Id": "CLI-04",
      ...(body === undefined ? {} : { "Content-Type": "application/json" }),
      ...headers
    },
    body: body === undefined ? undefined : JSON.stringify(body),
    signal: AbortSignal.timeout(10000)
  });
  if (!response.ok) throw new Error(`${method} ${path} failed with HTTP ${response.status}`);
  return response.json();
}

function p95(values) {
  return [...values].sort((a, b) => a - b)[Math.ceil(0.95 * values.length) - 1];
}

async function measureHistory() {
  const samples = [];
  const anchor = Date.UTC(2026, 10, 30, 23, 59, 59);
  for (let offset = 0; offset < 200000; offset += 10000) {
    const date = new Date(anchor - Math.max(offset, 1) * 1000).toISOString().slice(0, 19);
    const cursor = Buffer.from(`${date}|LOAD-${Math.max(offset, 1)}`).toString("base64url");
    const path = `/api/v1/cuentas/C-005/transferencias?limite=20&cursor=${cursor}`;
    const start = performance.now();
    await request(path);
    samples.push(performance.now() - start);
  }
  return samples;
}

async function measurePosts() {
  const samples = [];
  for (let index = 0; index < 30; index += 1) {
    const body = {
      cuentaOrigenId: "C-002",
      numeroCuentaDestino: "4012345678",
      monto: 1000,
      descripcion: "Prueba de rendimiento",
      simular: false
    };
    const start = performance.now();
    await request("/api/v1/transferencias", "POST", body, {
      "X-Cliente-Id": "CLI-01",
      "Idempotency-Key": randomUUID()
    });
    samples.push(performance.now() - start);
  }
  return samples;
}

const history = await measureHistory();
const posts = await measurePosts();
const historyP95 = p95(history);
const postP95 = p95(posts);
console.log(`GET historial (20 páginas con cursor sobre 200k filas): p95=${historyP95.toFixed(1)} ms, max=${Math.max(...history).toFixed(1)} ms`);
console.log(`POST transferencia (30 operaciones): p95=${postP95.toFixed(1)} ms, max=${Math.max(...posts).toFixed(1)} ms`);
if (historyP95 > 300 || postP95 > 400) {
  throw new Error("Los umbrales de rendimiento del enunciado no se cumplen en este equipo.");
}
