package co.bancoandino.transferencias.infraestructura.salida.persistencia;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import co.bancoandino.transferencias.aplicacion.puerto.salida.CuentaRepositorioPort;
import co.bancoandino.transferencias.dominio.modelo.Cuenta;
import co.bancoandino.transferencias.dominio.modelo.EstadoCuenta;

@Component
class CuentaPersistenciaAdapter implements CuentaRepositorioPort {

    private final CuentaJpaRepository repositorio;

    CuentaPersistenciaAdapter(CuentaJpaRepository repositorio) {
        this.repositorio = repositorio;
    }

    @Override
    public Map<String, Cuenta> bloquear(Collection<String> numeros) {
        return repositorio.bloquear(new TreeSet<>(numeros)).stream()
                .map(CuentaPersistenciaAdapter::aDominio)
                .collect(Collectors.toMap(Cuenta::numero, Function.identity()));
    }

    @Override
    public Optional<Cuenta> buscar(String numero) {
        return repositorio.findById(numero).map(CuentaPersistenciaAdapter::aDominio);
    }

    @Override
    public List<Cuenta> buscarPorCliente(String clienteId) {
        return repositorio.findByClienteIdOrderByNumero(clienteId).stream()
                .map(CuentaPersistenciaAdapter::aDominio)
                .toList();
    }

    @Override
    public void guardar(Cuenta cuenta) {
        // La entidad ya está bloqueada y administrada en esta transacción: solo cambia el saldo.
        CuentaEntity entidad = repositorio.findById(cuenta.numero())
                .orElseThrow(() -> new IllegalStateException("Cuenta no encontrada al guardar"));
        entidad.setSaldo(cuenta.saldo());
    }

    private static Cuenta aDominio(CuentaEntity e) {
        return new Cuenta(e.getNumero(), e.getClienteId(), e.getTitular(), e.getTipo(),
                EstadoCuenta.valueOf(e.getEstado()), e.getSaldo(), e.isExentaGmf());
    }
}
