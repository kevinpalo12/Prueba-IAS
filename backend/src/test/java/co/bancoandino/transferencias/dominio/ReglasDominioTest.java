package co.bancoandino.transferencias.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import co.bancoandino.transferencias.dominio.modelo.Cuenta;
import co.bancoandino.transferencias.dominio.modelo.Enmascarador;
import co.bancoandino.transferencias.dominio.modelo.EstadoCuenta;
import co.bancoandino.transferencias.dominio.modelo.ReglasTransferencia;

/** Pruebas unitarias del dominio: sin Spring ni base de datos. */
class ReglasDominioTest {

    @ParameterizedTest(name = "GMF de {0} = {1}")
    @CsvSource({
            "200000, 800",      // registro línea 29
            "12500000, 50000",  // registro líneas 08 y 17
            "1000000, 4000",
            "1000001, 4001",    // 4000,004 se redondea hacia arriba
            "1000, 4",
            "1001, 5"           // 4,004 → 5
    })
    void gmfEsCuatroPorMilRedondeadoHaciaArriba(long monto, long gmfEsperado) {
        assertThat(ReglasTransferencia.calcularGmf(monto, false)).isEqualTo(gmfEsperado);
    }

    @Test
    void cuentaExentaNoPagaGmf() {
        assertThat(ReglasTransferencia.calcularGmf(2_000_000, true)).isZero();
    }

    @Test
    void estadosDeCuentaSegunGlosario() {
        assertThat(EstadoCuenta.ACTIVA.puedeDebitar()).isTrue();
        assertThat(EstadoCuenta.ACTIVA.puedeRecibir()).isTrue();
        assertThat(EstadoCuenta.EMBARGADA.puedeDebitar()).isFalse();
        assertThat(EstadoCuenta.EMBARGADA.puedeRecibir()).isTrue();
        assertThat(EstadoCuenta.INACTIVA.puedeDebitar()).isFalse();
        assertThat(EstadoCuenta.INACTIVA.puedeRecibir()).isFalse();
    }

    @Test
    void debitarNoPermiteSaldoNegativo() {
        Cuenta andres = new Cuenta("0012000033", "C-118", "Andrés", "AHORROS", EstadoCuenta.ACTIVA, 1_004_000, false);
        assertThat(andres.debitar(1_004_000).saldo()).isZero();
        assertThatThrownBy(() -> andres.debitar(1_004_001)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void enmascaraDejandoLosUltimosCuatroDigitos() {
        assertThat(Enmascarador.cuenta("0012004410")).isEqualTo("XXXXXX4410");
    }
}
