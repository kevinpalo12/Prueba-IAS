// Comando único de pruebas: backend (JUnit) y frontend (Vitest + axe-core). Funciona en Windows, macOS y Linux.
import { spawnSync } from 'node:child_process';
import { resolve } from 'node:path';

const win = process.platform === 'win32';
const pasos = [
  // Ruta absoluta: cmd.exe puede no buscar ejecutables en el directorio actual.
  { nombre: 'backend', cwd: 'backend', cmd: `"${resolve('backend', win ? 'mvnw.cmd' : 'mvnw')}"`, args: ['-q', 'test'] },
  { nombre: 'frontend', cwd: 'frontend', cmd: 'npx', args: ['ng', 'test', '--watch=false'] },
];

for (const p of pasos) {
  console.log(`\n▶ Pruebas ${p.nombre}`);
  const r = spawnSync(p.cmd, p.args, { cwd: p.cwd, stdio: 'inherit', shell: win });
  if (r.status !== 0) {
    console.error(`✖ Fallaron las pruebas de ${p.nombre}`);
    process.exit(r.status ?? 1);
  }
  console.log(`✔ ${p.nombre} OK`);
}
