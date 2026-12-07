// Medición de rendimiento: 20 solicitudes concurrentes contra la API real (requiere el backend corriendo).
// Umbrales del enunciado: p95 GET ≤ 300 ms y p95 POST ≤ 500 ms.
// Uso: npm run perf   (variables opcionales: API=http://localhost:8080 TOTAL=400 CONCURRENCIA=20)
const API = process.env.API ?? 'http://localhost:8080';
const TOTAL = Number(process.env.TOTAL ?? 400);
const CONCURRENCIA = Number(process.env.CONCURRENCIA ?? 20);

async function token(clienteId) {
  const r = await fetch(`${API}/auth/token`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ clienteId }),
  });
  if (!r.ok) throw new Error(`No se obtuvo token (${r.status}). ¿Está corriendo el backend?`);
  return (await r.json()).accessToken;
}

function percentil(valores, p) {
  const o = [...valores].sort((a, b) => a - b);
  return o[Math.min(o.length - 1, Math.ceil((p / 100) * o.length) - 1)];
}

async function medir(nombre, umbral, peticion) {
  const tiempos = [];
  const errores = {};
  let siguiente = 0;
  async function trabajador() {
    while (siguiente < TOTAL) {
      const i = siguiente++;
      const t0 = performance.now();
      const r = await peticion(i);
      tiempos.push(performance.now() - t0);
      if (r.status >= 500) errores[r.status] = (errores[r.status] ?? 0) + 1;
      await r.arrayBuffer();
    }
  }
  const inicio = performance.now();
  await Promise.all(Array.from({ length: CONCURRENCIA }, trabajador));
  const total = (performance.now() - inicio) / 1000;
  const p50 = percentil(tiempos, 50), p95 = percentil(tiempos, 95), max = Math.max(...tiempos);
  const ok = p95 <= umbral;
  console.log(`${ok ? '✔' : '✖'} ${nombre}: n=${TOTAL} c=${CONCURRENCIA} p50=${p50.toFixed(1)}ms p95=${p95.toFixed(1)}ms ` +
    `max=${max.toFixed(1)}ms rps=${(TOTAL / total).toFixed(0)} umbral=${umbral}ms errores5xx=${JSON.stringify(errores)}`);
  return ok;
}

const tRecaudadora = await token('C-233');
const tTubos = await token('C-301');
const cabeceras = (t, cliente) => ({ Authorization: `Bearer ${t}`, 'X-Cliente-Id': cliente, 'Content-Type': 'application/json' });

// GET: la cuenta con más volumen (recaudadora 0012000017).
const okGet = await medir('GET /cuentas/0012000017/transferencias', 300, () =>
  fetch(`${API}/cuentas/0012000017/transferencias?limite=20`, { headers: cabeceras(tRecaudadora, 'C-233') }));

// POST: todas contra la MISMA cuenta destino (recaudadora) desde 4410 → peor caso de contención por bloqueo.
// Montos de 1.000 para no agotar saldo; al superar el límite diario responden 422 (también se miden: escriben el intento).
const okPost = await medir('POST /transferencias', 500, (i) =>
  fetch(`${API}/transferencias`, {
    method: 'POST',
    headers: { ...cabeceras(tTubos, 'C-301'), 'Idempotency-Key': `perf-${Date.now()}-${i}` },
    body: JSON.stringify({ cuentaOrigen: '0012004410', cuentaDestino: '0012000017', monto: 1000 }),
  }));

process.exit(okGet && okPost ? 0 : 1);
