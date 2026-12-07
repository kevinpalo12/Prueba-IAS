package co.bancoandino.transferencias.infraestructura.salida.persistencia;

import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface TransferenciaJpaRepository extends JpaRepository<TransferenciaEntity, String> {

    Optional<TransferenciaEntity> findByClienteIdAndIdempotencyKey(String clienteId, String idempotencyKey);

    /** Usa el índice (cuenta_origen, fecha, id). */
    @Query("""
            select coalesce(sum(t.monto), 0) from TransferenciaEntity t
            where t.cuentaOrigen = :cuenta and t.estado = 'EXITOSA'
              and t.fecha >= :desde and t.fecha < :hasta
            """)
    long sumarEnviadoExitoso(@Param("cuenta") String cuenta,
                             @Param("desde") LocalDateTime desde,
                             @Param("hasta") LocalDateTime hasta);
}
