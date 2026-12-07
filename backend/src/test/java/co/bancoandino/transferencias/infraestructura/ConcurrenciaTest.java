package co.bancoandino.transferencias.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import co.bancoandino.transferencias.BaseDatosLimpiaConfig;
import co.bancoandino.transferencias.aplicacion.puerto.entrada.RealizarTransferenciaUseCase;
import co.bancoandino.transferencias.aplicacion.puerto.entrada.RealizarTransferenciaUseCase.SolicitudTransferencia;
import co.bancoandino.transferencias.dominio.modelo.Transferencia;

/**
 * Solicitudes simultáneas sobre la misma cuenta (app y portal). Sin @Transactional: cada solicitud
 * confirma su propia transacción, como en producción.
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(BaseDatosLimpiaConfig.class)
class ConcurrenciaTest {

    @Autowired RealizarTransferenciaUseCase realizar;
    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void restaurarSemilla() {
        jdbc.update("DELETE FROM transferencia");
        jdbc.update("UPDATE cuenta SET saldo = 1004000 WHERE numero = '0012000033'");
        jdbc.update("UPDATE cuenta SET saldo = 15000000 WHERE numero = '0012004410'");
    }

    @Test
    void diezSolicitudesSimultaneasNuncaDejanSaldoNegativo() throws Exception {
        // Cada una debita 200.000 + 800 de GMF = 200.800; el saldo de 1.004.000 alcanza para exactamente 5.
        List<Transferencia> resultados = enParalelo(10, i ->
                new SolicitudTransferencia("C-118", "0012000033", "0012004410", 200_000, null, null));

        assertThat(resultados.stream().filter(Transferencia::esExitosa)).hasSize(5);
        assertThat(saldo("0012000033")).isZero();
        assertThat(saldo("0012004410")).isEqualTo(16_000_000);
    }

    @Test
    void mismaClaveDeIdempotenciaEnParaleloSoloDebitaUnaVez() throws Exception {
        List<Transferencia> resultados = enParalelo(5, i ->
                new SolicitudTransferencia("C-118", "0012000033", "0012004410", 200_000, null, "clave-paralela-01"));

        assertThat(resultados).extracting(Transferencia::id).containsOnly(resultados.get(0).id());
        assertThat(saldo("0012000033")).isEqualTo(803_200);
    }

    private List<Transferencia> enParalelo(int n, java.util.function.IntFunction<SolicitudTransferencia> solicitud)
            throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<Transferencia>> futuros = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            final int k = i;
            Callable<Transferencia> tarea = () -> {
                salida.await();
                return realizar.ejecutar(solicitud.apply(k));
            };
            futuros.add(pool.submit(tarea));
        }
        salida.countDown();
        List<Transferencia> resultados = new ArrayList<>();
        for (Future<Transferencia> f : futuros) {
            resultados.add(f.get());
        }
        pool.shutdown();
        return resultados;
    }

    private long saldo(String cuenta) {
        return jdbc.queryForObject("SELECT saldo FROM cuenta WHERE numero = ?", Long.class, cuenta);
    }
}
