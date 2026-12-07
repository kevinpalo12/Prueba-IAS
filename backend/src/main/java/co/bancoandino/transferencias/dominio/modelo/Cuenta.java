package co.bancoandino.transferencias.dominio.modelo;

/**
 * Cuenta de un asociado. Inmutable: debitar o acreditar devuelve una nueva instancia.
 *
 * @param numero     número de 10 dígitos
 * @param clienteId  código del asociado dueño (C-nnn)
 * @param titular    nombre del titular
 * @param tipo       AHORROS o CORRIENTE
 * @param estado     estado operativo
 * @param saldo      saldo en pesos enteros
 * @param exentaGmf  si sus débitos no pagan GMF
 */
public record Cuenta(
        String numero,
        String clienteId,
        String titular,
        String tipo,
        EstadoCuenta estado,
        long saldo,
        boolean exentaGmf) {

    public boolean perteneceA(String cliente) {
        return clienteId.equals(cliente);
    }

    public boolean cubre(long totalADebitar) {
        return saldo >= totalADebitar;
    }

    public Cuenta debitar(long valor) {
        if (!estado.puedeDebitar()) {
            throw new IllegalStateException("La cuenta no puede debitar en estado " + estado);
        }
        if (!cubre(valor)) {
            throw new IllegalStateException("Saldo insuficiente");
        }
        return new Cuenta(numero, clienteId, titular, tipo, estado, saldo - valor, exentaGmf);
    }

    public Cuenta acreditar(long valor) {
        if (!estado.puedeRecibir()) {
            throw new IllegalStateException("La cuenta no puede recibir en estado " + estado);
        }
        return new Cuenta(numero, clienteId, titular, tipo, estado, saldo + valor, exentaGmf);
    }
}
