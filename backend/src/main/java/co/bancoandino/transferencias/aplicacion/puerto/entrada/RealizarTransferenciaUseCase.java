package co.bancoandino.transferencias.aplicacion.puerto.entrada;

import co.bancoandino.transferencias.dominio.modelo.Transferencia;

/**
 * Caso de uso: realizar una transferencia entre cuentas del mismo banco.
 * Todo intento con formato válido queda registrado, aprobado o rechazado.
 */
public interface RealizarTransferenciaUseCase {

    /**
     * Ejecuta la transferencia en una sola transacción.
     *
     * @param solicitud datos ya validados en formato
     * @return el intento registrado (EXITOSA o RECHAZADA con su motivo)
     */
    Transferencia ejecutar(SolicitudTransferencia solicitud);

    /**
     * @param idempotencyKey  clave que envía el cliente por cada operación; null si no la envía
     */
    record SolicitudTransferencia(
            String clienteId,
            String cuentaOrigen,
            String cuentaDestino,
            long monto,
            String descripcion,
            String idempotencyKey) {
    }
}
