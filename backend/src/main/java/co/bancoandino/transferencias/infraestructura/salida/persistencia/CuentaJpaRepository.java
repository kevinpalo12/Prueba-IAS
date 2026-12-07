package co.bancoandino.transferencias.infraestructura.salida.persistencia;

import java.util.Collection;
import java.util.List;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface CuentaJpaRepository extends JpaRepository<CuentaEntity, String> {

    /** SELECT … FOR UPDATE en orden de número: evita interbloqueos entre operaciones cruzadas. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CuentaEntity c where c.numero in :numeros order by c.numero")
    List<CuentaEntity> bloquear(@Param("numeros") Collection<String> numeros);

    List<CuentaEntity> findByClienteIdOrderByNumero(String clienteId);
}
