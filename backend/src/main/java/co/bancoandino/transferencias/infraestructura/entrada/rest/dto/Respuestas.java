package co.bancoandino.transferencias.infraestructura.entrada.rest.dto;

import java.time.Instant;
import java.util.List;

import co.bancoandino.transferencias.dominio.modelo.Cuenta;
import co.bancoandino.transferencias.dominio.modelo.Enmascarador;
import co.bancoandino.transferencias.dominio.modelo.Movimiento;
import co.bancoandino.transferencias.dominio.modelo.Transferencia;

/** Respuestas de la API. Nunca exponen entidades ni números de cuenta de terceros completos. */
public final class Respuestas {

    private Respuestas() {
    }

    /** 201 de POST /transferencias. */
    public record TransferenciaExitosa(String id, String estado, long monto, long gmf, long saldoOrigen,
                                       Instant fecha) {
        public static TransferenciaExitosa de(Transferencia t) {
            return new TransferenciaExitosa(t.id(), t.estado().name(), t.monto(), t.gmf(),
                    t.saldoOrigenDespues(), t.fecha());
        }
    }

    /** 422 de POST /transferencias. */
    public record TransferenciaRechazada(String id, String estado, String motivo) {
        public static TransferenciaRechazada de(Transferencia t) {
            return new TransferenciaRechazada(t.id(), t.estado().name(), t.motivo().name());
        }
    }

    /** Error genérico: {"codigo", "mensaje"}. */
    public record Error(String codigo, String mensaje) {
    }

    /** Elemento de GET /cuentas/{numero}/transferencias: la contraparte va enmascarada. */
    public record MovimientoResponse(String id, Instant fecha, String sentido, String contraparte,
                                     long monto, long gmf, String estado) {
        public static MovimientoResponse de(Movimiento m) {
            return new MovimientoResponse(m.id(), m.fecha(), m.sentido().name(),
                    Enmascarador.cuenta(m.contraparte()), m.monto(), m.gmf(), m.estado().name());
        }
    }

    /** Página de movimientos con cursor opaco para la siguiente; null si no hay más. */
    public record PaginaResponse(List<MovimientoResponse> items, String siguienteCursor) {
    }

    /** Cuenta propia del cliente (no es de un tercero: el número va completo). */
    public record CuentaResponse(String numero, String tipo, String estado, long saldo, boolean exentaGmf) {
        public static CuentaResponse de(Cuenta c) {
            return new CuentaResponse(c.numero(), c.tipo(), c.estado().name(), c.saldo(), c.exentaGmf());
        }
    }
}
