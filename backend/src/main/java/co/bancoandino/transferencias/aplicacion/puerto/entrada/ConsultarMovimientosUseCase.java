package co.bancoandino.transferencias.aplicacion.puerto.entrada;

import co.bancoandino.transferencias.dominio.modelo.PaginaMovimientos;
import co.bancoandino.transferencias.dominio.modelo.PaginaMovimientos.Cursor;

/**
 * Caso de uso: consultar las transferencias recientes (enviadas y recibidas) de una cuenta del cliente.
 */
public interface ConsultarMovimientosUseCase {

    int LIMITE_POR_DEFECTO = 20;
    int LIMITE_MAXIMO = 50;

    /**
     * @param cursor  posición desde la que continuar; null para la primera página
     * @param limite  cantidad de elementos, entre 1 y {@link #LIMITE_MAXIMO}
     * @throws co.bancoandino.transferencias.dominio.excepcion.CuentaNoAutorizadaException
     *         si la cuenta no pertenece al cliente
     */
    PaginaMovimientos consultar(String clienteId, String numeroCuenta, Cursor cursor, int limite);
}
