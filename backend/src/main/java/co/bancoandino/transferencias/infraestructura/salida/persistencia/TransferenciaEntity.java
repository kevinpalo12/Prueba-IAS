package co.bancoandino.transferencias.infraestructura.salida.persistencia;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Mapeo JPA de la tabla transferencia. La fecha se guarda como LocalDateTime en UTC
 * (el adaptador convierte desde/hacia Instant).
 */
@Entity
@Table(name = "transferencia")
public class TransferenciaEntity {

    @Id
    @Column(name = "id", length = 36)
    private String id;

    @Column(name = "cliente_id", nullable = false, length = 10)
    private String clienteId;

    @Column(name = "cuenta_origen", nullable = false, length = 10)
    private String cuentaOrigen;

    @Column(name = "cuenta_destino", nullable = false, length = 10)
    private String cuentaDestino;

    @Column(name = "monto", nullable = false)
    private long monto;

    @Column(name = "gmf", nullable = false)
    private long gmf;

    @Column(name = "descripcion", length = 60)
    private String descripcion;

    @Column(name = "estado", nullable = false, length = 10)
    private String estado;

    @Column(name = "motivo", length = 30)
    private String motivo;

    @Column(name = "fecha", nullable = false)
    private LocalDateTime fecha;

    @Column(name = "idempotency_key", length = 64)
    private String idempotencyKey;

    @Column(name = "saldo_origen_despues")
    private Long saldoOrigenDespues;

    protected TransferenciaEntity() {
    }

    TransferenciaEntity(String id, String clienteId, String cuentaOrigen, String cuentaDestino, long monto,
                        long gmf, String descripcion, String estado, String motivo, LocalDateTime fecha,
                        String idempotencyKey, Long saldoOrigenDespues) {
        this.id = id;
        this.clienteId = clienteId;
        this.cuentaOrigen = cuentaOrigen;
        this.cuentaDestino = cuentaDestino;
        this.monto = monto;
        this.gmf = gmf;
        this.descripcion = descripcion;
        this.estado = estado;
        this.motivo = motivo;
        this.fecha = fecha;
        this.idempotencyKey = idempotencyKey;
        this.saldoOrigenDespues = saldoOrigenDespues;
    }

    String getId() { return id; }
    String getClienteId() { return clienteId; }
    String getCuentaOrigen() { return cuentaOrigen; }
    String getCuentaDestino() { return cuentaDestino; }
    long getMonto() { return monto; }
    long getGmf() { return gmf; }
    String getDescripcion() { return descripcion; }
    String getEstado() { return estado; }
    String getMotivo() { return motivo; }
    LocalDateTime getFecha() { return fecha; }
    String getIdempotencyKey() { return idempotencyKey; }
    Long getSaldoOrigenDespues() { return saldoOrigenDespues; }
}
