import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  CuentaPropia,
  Pagina,
  SolicitudTransferencia,
  TransferenciaExitosa,
} from '../domain/models/transferencia';
import { environment } from '../../environments/environment';

@Injectable({ providedIn: 'root' })
export class TransferenciasApi {
  private readonly http = inject(HttpClient);

  cuentas(): Observable<CuentaPropia[]> {
    return this.http.get<CuentaPropia[]>(`${environment.apiUrl}/cuentas`);
  }

  movimientos(numero: string, limite = 10): Observable<Pagina> {
    // El número propio va en la ruta (lo define el contrato); nunca el de un tercero.
    return this.http.get<Pagina>(`${environment.apiUrl}/cuentas/${numero}/transferencias`, { params: { limite } });
  }

  /** La clave de idempotencia se reutiliza al reintentar la MISMA operación: evita el duplicado del incidente. */
  transferir(solicitud: SolicitudTransferencia, idempotencyKey: string): Observable<TransferenciaExitosa> {
    return this.http.post<TransferenciaExitosa>(`${environment.apiUrl}/transferencias`, solicitud, {
      headers: new HttpHeaders({ 'Idempotency-Key': idempotencyKey }),
    });
  }
}
