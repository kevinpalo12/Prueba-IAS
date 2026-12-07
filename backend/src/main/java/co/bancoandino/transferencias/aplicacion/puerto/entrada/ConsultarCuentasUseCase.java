package co.bancoandino.transferencias.aplicacion.puerto.entrada;

import java.util.List;

import co.bancoandino.transferencias.dominio.modelo.Cuenta;

/**
 * Caso de uso: listar las cuentas propias del cliente (para elegir la cuenta origen).
 */
public interface ConsultarCuentasUseCase {

    List<Cuenta> deCliente(String clienteId);
}
