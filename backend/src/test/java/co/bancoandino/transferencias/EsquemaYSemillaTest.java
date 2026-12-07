package co.bancoandino.transferencias;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@ActiveProfiles("test")
@Import(BaseDatosLimpiaConfig.class)
@Transactional
class EsquemaYSemillaTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void cargaLasSeisCuentasSemilla() {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM cuenta", Integer.class);
        assertThat(total).isEqualTo(6);
    }

    @Test
    void cuentaSemillaConservaEstadoSaldoYExencion() {
        Map<String, Object> laura = jdbc.queryForMap(
                "SELECT cliente_id, estado, saldo, exenta_gmf FROM cuenta WHERE numero = '0012000025'");
        assertThat(laura)
                .containsEntry("cliente_id", "C-104")
                .containsEntry("estado", "ACTIVA")
                .containsEntry("saldo", 2_000_000L)
                .containsEntry("exenta_gmf", true);
    }

    @Test
    void laBaseRechazaSaldosNegativos() {
        assertThatThrownBy(() -> jdbc.update("UPDATE cuenta SET saldo = -1 WHERE numero = '0012000033'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void laBaseRechazaClaveDeIdempotenciaRepetidaDelMismoCliente() {
        String insert = """
                INSERT INTO transferencia (id, cliente_id, cuenta_origen, cuenta_destino, monto, estado, fecha, idempotency_key)
                VALUES (?, 'C-118', '0012000033', '0012004410', 1000, 'EXITOSA', CURRENT_TIMESTAMP, 'clave-1')
                """;
        jdbc.update(insert, "t-1");
        assertThatThrownBy(() -> jdbc.update(insert, "t-2"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
