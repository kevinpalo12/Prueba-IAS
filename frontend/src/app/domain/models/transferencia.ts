/** Modelos del dominio de transferencias: reflejan el contrato de la API (Respuestas.java). */

export interface CuentaPropia {
  numero: string;
  tipo: string;
  estado: string;
  saldo: number;
  exentaGmf: boolean;
}

export interface Movimiento {
  id: string;
  fecha: string;
  sentido: 'ENVIADA' | 'RECIBIDA';
  contraparte: string; // ya enmascarada por el servidor
  monto: number;
  gmf: number;
  estado: 'EXITOSA' | 'RECHAZADA';
}

export interface Pagina {
  items: Movimiento[];
  siguienteCursor: string | null;
}

export interface SolicitudTransferencia {
  cuentaOrigen: string;
  cuentaDestino: string;
  monto: number;
  descripcion?: string;
}

export interface TransferenciaExitosa {
  id: string;
  estado: 'EXITOSA';
  monto: number;
  gmf: number;
  saldoOrigen: number;
  fecha: string;
}

export interface TransferenciaRechazada {
  id: string;
  estado: 'RECHAZADA';
  motivo: string;
}
