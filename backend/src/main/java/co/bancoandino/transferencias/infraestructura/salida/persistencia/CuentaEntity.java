package co.bancoandino.transferencias.infraestructura.salida.persistencia;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Mapeo JPA de la tabla cuenta. Solo vive en el adaptador: el dominio usa {@code Cuenta}. */
@Entity
@Table(name = "cuenta")
public class CuentaEntity {

    @Id
    @Column(name = "numero", length = 10)
    private String numero;

    @Column(name = "cliente_id", nullable = false, length = 10)
    private String clienteId;

    @Column(name = "titular", nullable = false, length = 120)
    private String titular;

    @Column(name = "tipo", nullable = false, length = 20)
    private String tipo;

    @Column(name = "estado", nullable = false, length = 10)
    private String estado;

    @Column(name = "saldo", nullable = false)
    private long saldo;

    @Column(name = "exenta_gmf", nullable = false)
    private boolean exentaGmf;

    protected CuentaEntity() {
    }

    public CuentaEntity(String numero, String clienteId, String titular, String tipo,
                        String estado, long saldo, boolean exentaGmf) {
        this.numero = numero;
        this.clienteId = clienteId;
        this.titular = titular;
        this.tipo = tipo;
        this.estado = estado;
        this.saldo = saldo;
        this.exentaGmf = exentaGmf;
    }

    public String getNumero() { return numero; }
    public String getClienteId() { return clienteId; }
    public String getTitular() { return titular; }
    public String getTipo() { return tipo; }
    public String getEstado() { return estado; }
    public long getSaldo() { return saldo; }
    public boolean isExentaGmf() { return exentaGmf; }

    void setSaldo(long saldo) { this.saldo = saldo; }
}
