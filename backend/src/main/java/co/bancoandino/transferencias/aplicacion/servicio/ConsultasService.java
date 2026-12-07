package co.bancoandino.transferencias.aplicacion.servicio;

import java.util.List;

import co.bancoandino.transferencias.aplicacion.puerto.entrada.ConsultarCuentasUseCase;
import co.bancoandino.transferencias.aplicacion.puerto.entrada.ConsultarMovimientosUseCase;
import co.bancoandino.transferencias.aplicacion.puerto.salida.CuentaRepositorioPort;
import co.bancoandino.transferencias.aplicacion.puerto.salida.TransferenciaRepositorioPort;
import co.bancoandino.transferencias.dominio.excepcion.CuentaNoAutorizadaException;
import co.bancoandino.transferencias.dominio.modelo.Cuenta;
import co.bancoandino.transferencias.dominio.modelo.PaginaMovimientos;
import co.bancoandino.transferencias.dominio.modelo.PaginaMovimientos.Cursor;

/**
 * Consultas de solo lectura: cuentas del cliente y movimientos de una cuenta.
 */
public class ConsultasService implements ConsultarCuentasUseCase, ConsultarMovimientosUseCase {

    private final CuentaRepositorioPort cuentas;
    private final TransferenciaRepositorioPort transferencias;

    public ConsultasService(CuentaRepositorioPort cuentas, TransferenciaRepositorioPort transferencias) {
        this.cuentas = cuentas;
        this.transferencias = transferencias;
    }

    @Override
    public List<Cuenta> deCliente(String clienteId) {
        return cuentas.buscarPorCliente(clienteId);
    }

    @Override
    public PaginaMovimientos consultar(String clienteId, String numeroCuenta, Cursor cursor, int limite) {
        boolean esPropia = cuentas.buscar(numeroCuenta)
                .map(c -> c.perteneceA(clienteId))
                .orElse(false);
        if (!esPropia) {
            throw new CuentaNoAutorizadaException();
        }
        int limiteSeguro = Math.max(1, Math.min(limite, LIMITE_MAXIMO));
        return transferencias.listarMovimientos(numeroCuenta, cursor, limiteSeguro);
    }
}
