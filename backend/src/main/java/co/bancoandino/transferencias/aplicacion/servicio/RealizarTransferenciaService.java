package co.bancoandino.transferencias.aplicacion.servicio;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import co.bancoandino.transferencias.aplicacion.puerto.entrada.RealizarTransferenciaUseCase;
import co.bancoandino.transferencias.aplicacion.puerto.salida.CuentaRepositorioPort;
import co.bancoandino.transferencias.aplicacion.puerto.salida.TransferenciaRepositorioPort;
import co.bancoandino.transferencias.dominio.modelo.Cuenta;
import co.bancoandino.transferencias.dominio.modelo.EstadoTransferencia;
import co.bancoandino.transferencias.dominio.modelo.MotivoRechazo;
import co.bancoandino.transferencias.dominio.modelo.ReglasTransferencia;
import co.bancoandino.transferencias.dominio.modelo.Transferencia;

/**
 * Aplica las reglas de negocio de una transferencia. No conoce Spring ni la base de datos:
 * la transacción la abre el adaptador que envuelve este servicio.
 *
 * <p>Orden de evaluación: idempotencia → propiedad del origen (403) → MISMA_CUENTA → CUENTA_INEXISTENTE
 * → CUENTA_NO_OPERA → LIMITE_DIARIO → SALDO_INSUFICIENTE.
 */
public class RealizarTransferenciaService implements RealizarTransferenciaUseCase {

    /** Los asociados operan en hora de Colombia: el "día" del límite diario es el de esta zona. */
    public static final ZoneId ZONA_BANCO = ZoneId.of("America/Bogota");

    private final CuentaRepositorioPort cuentas;
    private final TransferenciaRepositorioPort transferencias;
    private final Clock reloj;

    public RealizarTransferenciaService(CuentaRepositorioPort cuentas,
                                        TransferenciaRepositorioPort transferencias,
                                        Clock reloj) {
        this.cuentas = cuentas;
        this.transferencias = transferencias;
        this.reloj = reloj;
    }

    @Override
    public Transferencia ejecutar(SolicitudTransferencia s) {
        // 1. Bloquear primero: así dos solicitudes simultáneas sobre la misma cuenta (app y portal)
        //    o con la misma clave de idempotencia se serializan y la segunda ve el resultado de la primera.
        Map<String, Cuenta> bloqueadas = cuentas.bloquear(List.of(s.cuentaOrigen(), s.cuentaDestino()));

        Optional<Transferencia> previa = buscarPrevia(s);
        if (previa.isPresent()) {
            return previa.get();
        }

        Cuenta origen = bloqueadas.get(s.cuentaOrigen());
        if (origen == null || !origen.perteneceA(s.clienteId())) {
            return rechazar(s, MotivoRechazo.ORIGEN_NO_AUTORIZADO);
        }
        if (s.cuentaOrigen().equals(s.cuentaDestino())) {
            return rechazar(s, MotivoRechazo.MISMA_CUENTA);
        }
        Cuenta destino = bloqueadas.get(s.cuentaDestino());
        if (destino == null) {
            return rechazar(s, MotivoRechazo.CUENTA_INEXISTENTE);
        }
        if (!origen.estado().puedeDebitar() || !destino.estado().puedeRecibir()) {
            return rechazar(s, MotivoRechazo.CUENTA_NO_OPERA);
        }
        if (enviadoHoy(origen.numero()) + s.monto() > ReglasTransferencia.LIMITE_DIARIO) {
            return rechazar(s, MotivoRechazo.LIMITE_DIARIO);
        }
        long gmf = ReglasTransferencia.calcularGmf(s.monto(), origen.exentaGmf());
        long totalDebito = s.monto() + gmf;
        if (!origen.cubre(totalDebito)) {
            return rechazar(s, MotivoRechazo.SALDO_INSUFICIENTE);
        }

        Cuenta origenDebitada = origen.debitar(totalDebito);
        cuentas.guardar(origenDebitada);
        cuentas.guardar(destino.acreditar(s.monto()));

        Transferencia exitosa = nueva(s, gmf, EstadoTransferencia.EXITOSA, null, origenDebitada.saldo());
        transferencias.guardar(exitosa);
        return exitosa;
    }

    private Optional<Transferencia> buscarPrevia(SolicitudTransferencia s) {
        if (s.idempotencyKey() == null) {
            return Optional.empty();
        }
        return transferencias.buscarPorIdempotencia(s.clienteId(), s.idempotencyKey());
    }

    private long enviadoHoy(String cuentaOrigen) {
        LocalDate hoy = LocalDate.now(reloj.withZone(ZONA_BANCO));
        Instant desde = hoy.atStartOfDay(ZONA_BANCO).toInstant();
        Instant hasta = hoy.plusDays(1).atStartOfDay(ZONA_BANCO).toInstant();
        return transferencias.sumarEnviadoExitoso(cuentaOrigen, desde, hasta);
    }

    private Transferencia rechazar(SolicitudTransferencia s, MotivoRechazo motivo) {
        Transferencia rechazada = nueva(s, 0, EstadoTransferencia.RECHAZADA, motivo, null);
        transferencias.guardar(rechazada);
        return rechazada;
    }

    private Transferencia nueva(SolicitudTransferencia s, long gmf, EstadoTransferencia estado,
                                MotivoRechazo motivo, Long saldoOrigenDespues) {
        return new Transferencia(
                UUID.randomUUID().toString(),
                s.clienteId(),
                s.cuentaOrigen(),
                s.cuentaDestino(),
                s.monto(),
                gmf,
                s.descripcion(),
                estado,
                motivo,
                Instant.now(reloj).truncatedTo(ChronoUnit.MILLIS),
                s.idempotencyKey(),
                saldoOrigenDespues);
    }
}
