import { Injectable, signal } from '@angular/core';

export const CLIENTES_DEMO = ['C-233', 'C-104', 'C-118', 'C-150', 'C-301'];

/**
 * Sesión simulada: el enunciado no incluye autenticación; el cliente se elige en pantalla y viaja en la
 * cabecera X-Cliente-Id. En producción vendría de un token del IdP (ver RIESGOS.md).
 */
@Injectable({ providedIn: 'root' })
export class SesionCliente {
  readonly clienteId = signal(CLIENTES_DEMO[0]);
}
