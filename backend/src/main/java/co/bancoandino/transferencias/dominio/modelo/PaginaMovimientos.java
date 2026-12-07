package co.bancoandino.transferencias.dominio.modelo;

import java.time.Instant;
import java.util.List;

/**
 * Página de movimientos ordenada del más reciente al más antiguo (paginación por cursor / keyset).
 *
 * @param siguiente  posición desde la cual pedir la siguiente página; null si no hay más
 */
public record PaginaMovimientos(List<Movimiento> items, Cursor siguiente) {

    /** Posición en el listado: el último (fecha, id) entregado. */
    public record Cursor(Instant fecha, String id) {
    }
}
