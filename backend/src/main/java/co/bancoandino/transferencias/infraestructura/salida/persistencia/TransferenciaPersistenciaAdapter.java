package co.bancoandino.transferencias.infraestructura.salida.persistencia;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import co.bancoandino.transferencias.aplicacion.puerto.salida.TransferenciaRepositorioPort;
import co.bancoandino.transferencias.dominio.modelo.EstadoTransferencia;
import co.bancoandino.transferencias.dominio.modelo.MotivoRechazo;
import co.bancoandino.transferencias.dominio.modelo.Movimiento;
import co.bancoandino.transferencias.dominio.modelo.PaginaMovimientos;
import co.bancoandino.transferencias.dominio.modelo.PaginaMovimientos.Cursor;
import co.bancoandino.transferencias.dominio.modelo.Transferencia;

@Component
class TransferenciaPersistenciaAdapter implements TransferenciaRepositorioPort {

    /*
     * Listado keyset: dos consultas indexadas (enviadas por cuenta_origen, recibidas por cuenta_destino),
     * cada una limitada, unidas con UNION ALL y recortadas de nuevo. Un "OR" entre ambas columnas
     * impediría usar los índices y obligaría a recorrer la tabla (causa del 504 del 3 de noviembre).
     * Las enviadas incluyen los rechazos del propio cliente, excepto los intentos no autorizados de terceros.
     */
    private static final String ENVIADAS = """
            SELECT id, fecha, 'ENVIADA' AS sentido, cuenta_destino AS contraparte, monto, gmf, estado
            FROM transferencia
            WHERE cuenta_origen = :cuenta AND (motivo IS NULL OR motivo <> 'ORIGEN_NO_AUTORIZADO') %s
            ORDER BY fecha DESC, id DESC LIMIT :limite
            """;
    private static final String RECIBIDAS = """
            SELECT id, fecha, 'RECIBIDA' AS sentido, cuenta_origen AS contraparte, monto, 0 AS gmf, estado
            FROM transferencia
            WHERE cuenta_destino = :cuenta AND estado = 'EXITOSA' %s
            ORDER BY fecha DESC, id DESC LIMIT :limite
            """;
    private static final String CONDICION_CURSOR = "AND (fecha < :fecha OR (fecha = :fecha AND id < :id))";

    private final TransferenciaJpaRepository repositorio;
    private final NamedParameterJdbcTemplate jdbc;

    TransferenciaPersistenciaAdapter(TransferenciaJpaRepository repositorio, NamedParameterJdbcTemplate jdbc) {
        this.repositorio = repositorio;
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Transferencia> buscarPorIdempotencia(String clienteId, String idempotencyKey) {
        return repositorio.findByClienteIdAndIdempotencyKey(clienteId, idempotencyKey)
                .map(TransferenciaPersistenciaAdapter::aDominio);
    }

    @Override
    public long sumarEnviadoExitoso(String cuentaOrigen, Instant desde, Instant hasta) {
        return repositorio.sumarEnviadoExitoso(cuentaOrigen, aUtc(desde), aUtc(hasta));
    }

    @Override
    public void guardar(Transferencia t) {
        // saveAndFlush: si la clave de idempotencia ya existe, la violación de unicidad se detecta aquí.
        repositorio.saveAndFlush(new TransferenciaEntity(
                t.id(), t.clienteId(), t.cuentaOrigen(), t.cuentaDestino(), t.monto(), t.gmf(),
                t.descripcion(), t.estado().name(), t.motivo() == null ? null : t.motivo().name(),
                aUtc(t.fecha()), t.idempotencyKey(), t.saldoOrigenDespues()));
    }

    @Override
    public PaginaMovimientos listarMovimientos(String numeroCuenta, Cursor cursor, int limite) {
        String condicion = cursor == null ? "" : CONDICION_CURSOR;
        String sql = "SELECT * FROM ((" + ENVIADAS.formatted(condicion) + ") UNION ALL ("
                + RECIBIDAS.formatted(condicion) + ")) m ORDER BY fecha DESC, id DESC LIMIT :limitePagina";

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("cuenta", numeroCuenta)
                .addValue("limite", limite + 1)          // uno extra para saber si hay otra página
                .addValue("limitePagina", limite + 1);
        if (cursor != null) {
            params.addValue("fecha", Timestamp.valueOf(aUtc(cursor.fecha())))
                  .addValue("id", cursor.id());
        }

        List<Movimiento> filas = jdbc.query(sql, params, MOVIMIENTO);
        if (filas.size() <= limite) {
            return new PaginaMovimientos(filas, null);
        }
        List<Movimiento> pagina = filas.subList(0, limite);
        Movimiento ultimo = pagina.get(pagina.size() - 1);
        return new PaginaMovimientos(List.copyOf(pagina), new Cursor(ultimo.fecha(), ultimo.id()));
    }

    private static final RowMapper<Movimiento> MOVIMIENTO = (rs, i) -> new Movimiento(
            rs.getString("id"),
            rs.getTimestamp("fecha").toLocalDateTime().toInstant(ZoneOffset.UTC),
            Movimiento.Sentido.valueOf(rs.getString("sentido")),
            rs.getString("contraparte"),
            rs.getLong("monto"),
            rs.getLong("gmf"),
            EstadoTransferencia.valueOf(rs.getString("estado")));

    private static Transferencia aDominio(TransferenciaEntity e) {
        return new Transferencia(e.getId(), e.getClienteId(), e.getCuentaOrigen(), e.getCuentaDestino(),
                e.getMonto(), e.getGmf(), e.getDescripcion(), EstadoTransferencia.valueOf(e.getEstado()),
                e.getMotivo() == null ? null : MotivoRechazo.valueOf(e.getMotivo()),
                e.getFecha().toInstant(ZoneOffset.UTC), e.getIdempotencyKey(), e.getSaldoOrigenDespues());
    }

    private static LocalDateTime aUtc(Instant instante) {
        return LocalDateTime.ofInstant(instante, ZoneOffset.UTC);
    }
}
