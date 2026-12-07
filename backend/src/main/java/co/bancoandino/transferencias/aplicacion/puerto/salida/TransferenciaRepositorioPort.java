package co.bancoandino.transferencias.aplicacion.puerto.salida;

import java.time.Instant;
import java.util.Optional;

import co.bancoandino.transferencias.dominio.modelo.PaginaMovimientos;
import co.bancoandino.transferencias.dominio.modelo.PaginaMovimientos.Cursor;
import co.bancoandino.transferencias.dominio.modelo.Transferencia;

/**
 * Puerto de salida hacia la persistencia de intentos de transferencia.
 */
public interface TransferenciaRepositorioPort {

    Optional<Transferencia> buscarPorIdempotencia(String clienteId, String idempotencyKey);

    /** Suma de montos EXITOSOS debitados de la cuenta en el intervalo [desde, hasta). */
    long sumarEnviadoExitoso(String cuentaOrigen, Instant desde, Instant hasta);

    void guardar(Transferencia transferencia);

    /** Movimientos de la cuenta del más reciente al más antiguo, a partir del cursor. */
    PaginaMovimientos listarMovimientos(String numeroCuenta, Cursor cursor, int limite);
}
