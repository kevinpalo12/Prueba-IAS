package co.bancoandino.transferencias.infraestructura.config;

import org.springframework.transaction.support.TransactionTemplate;

import co.bancoandino.transferencias.aplicacion.puerto.entrada.RealizarTransferenciaUseCase;
import co.bancoandino.transferencias.dominio.modelo.Transferencia;

/**
 * Decorador que ejecuta el caso de uso dentro de una transacción.
 * Mantiene la capa de aplicación libre de anotaciones de Spring.
 * Los rechazos son resultados (no excepciones), así que su registro se confirma con commit.
 */
class TransaccionalRealizarTransferencia implements RealizarTransferenciaUseCase {

    private final RealizarTransferenciaUseCase delegado;
    private final TransactionTemplate transaccion;

    TransaccionalRealizarTransferencia(RealizarTransferenciaUseCase delegado, TransactionTemplate transaccion) {
        this.delegado = delegado;
        this.transaccion = transaccion;
    }

    @Override
    public Transferencia ejecutar(SolicitudTransferencia solicitud) {
        return transaccion.execute(estado -> delegado.ejecutar(solicitud));
    }
}
