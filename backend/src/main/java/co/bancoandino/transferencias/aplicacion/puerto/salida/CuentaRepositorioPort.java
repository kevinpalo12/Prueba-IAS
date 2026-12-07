package co.bancoandino.transferencias.aplicacion.puerto.salida;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import co.bancoandino.transferencias.dominio.modelo.Cuenta;

/**
 * Puerto de salida hacia la persistencia de cuentas.
 */
public interface CuentaRepositorioPort {

    /**
     * Obtiene las cuentas indicadas bloqueándolas para escritura hasta el fin de la transacción.
     * Las bloquea en orden de número para que dos operaciones cruzadas no se interbloqueen.
     *
     * @return mapa número → cuenta; las cuentas inexistentes no aparecen
     */
    Map<String, Cuenta> bloquear(Collection<String> numeros);

    Optional<Cuenta> buscar(String numero);

    List<Cuenta> buscarPorCliente(String clienteId);

    void guardar(Cuenta cuenta);
}
