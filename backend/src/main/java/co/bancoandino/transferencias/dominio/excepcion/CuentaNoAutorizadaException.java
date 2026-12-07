package co.bancoandino.transferencias.dominio.excepcion;

/**
 * La cuenta no pertenece al cliente autenticado (o no existe: no se revela la diferencia).
 */
public class CuentaNoAutorizadaException extends RuntimeException {

    public CuentaNoAutorizadaException() {
        super("La cuenta no pertenece al cliente");
    }
}
