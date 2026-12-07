package co.bancoandino.transferencias.dominio.modelo;

import java.time.Instant;

/**
 * Transferencia vista desde una cuenta: enviada o recibida.
 *
 * @param contraparte  número completo de la otra cuenta; se enmascara al salir del dominio
 */
public record Movimiento(
        String id,
        Instant fecha,
        Sentido sentido,
        String contraparte,
        long monto,
        long gmf,
        EstadoTransferencia estado) {

    public enum Sentido {
        ENVIADA,
        RECIBIDA
    }
}
