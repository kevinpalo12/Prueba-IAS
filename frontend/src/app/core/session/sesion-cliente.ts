import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, map, tap } from 'rxjs';
import { environment } from '../../../environments/environment';

export const CLIENTES_DEMO = ['C-233', 'C-104', 'C-118', 'C-150', 'C-301'];

interface TokenResponse {
  accessToken: string;
  tokenType: 'Bearer';
  expiresIn: number;
}

/**
 * Sesión del asociado: JWT (OAuth2 Bearer) + cliente que viaja en X-Cliente-Id. El servidor exige que ambos
 * coincidan, así cada transferencia queda atribuida al usuario autenticado.
 * El token vive SOLO en memoria (signal): nunca en localStorage/sessionStorage, para que un XSS o un equipo
 * compartido no lo dejen expuesto. En desarrollo lo emite POST /auth/token; en producción, el IdP (flujo PKCE).
 */
@Injectable({ providedIn: 'root' })
export class SesionCliente {
  private readonly http = inject(HttpClient);
  readonly clienteId = signal(CLIENTES_DEMO[0]);
  readonly token = signal<string | null>(null);

  autenticar(clienteId: string): Observable<void> {
    this.token.set(null);
    this.clienteId.set(clienteId);
    return this.http
      .post<TokenResponse>(`${environment.apiUrl}/auth/token`, { clienteId })
      .pipe(tap((r) => this.token.set(r.accessToken)), map(() => undefined));
  }
}
