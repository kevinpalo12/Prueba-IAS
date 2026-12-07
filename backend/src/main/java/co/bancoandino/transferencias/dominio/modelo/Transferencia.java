package co.bancoandino.transferencias.dominio.modelo;

import java.time.Instant;

/**
 * Intento de transferencia, aprobado o rechazado. Se conserva por cinco años.
 *
 * @param motivo              motivo del rechazo; null si fue exitosa
 * @param saldoOrigenDespues  saldo de la cuenta origen tras la operación; null si fue rechazada
 */
public record Transferencia(
        String id,
        String clienteId,
        String cuentaOrigen,
        String cuentaDestino,
        long monto,
        long gmf,
        String descripcion,
        EstadoTransferencia estado,
        MotivoRechazo motivo,
        Instant fecha,
        String idempotencyKey,
        Long saldoOrigenDespues) {

    public boolean esExitosa() {
        return estado == EstadoTransferencia.EXITOSA;
    }

    public boolean esNoAutorizada() {
        return motivo == MotivoRechazo.ORIGEN_NO_AUTORIZADO;
    }
}
