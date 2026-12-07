package co.bancoandino.transferencias.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import co.bancoandino.transferencias.BaseDatosLimpiaConfig;

/**
 * Reglas de negocio de la API con las cuentas semilla (sección 4.1).
 * Cada prueba corre en una transacción que se revierte: todas parten de los saldos originales.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(BaseDatosLimpiaConfig.class)
@Transactional
class TransferenciaApiTest {

    // Cuentas semilla
    static final String ACUEDUCTO = "0012000017"; // C-233, recaudadora
    static final String LAURA = "0012000025";     // C-104, exenta, 2.000.000
    static final String ANDRES = "0012000033";    // C-118, 1.004.000
    static final String FERRETERIA = "0012000041"; // C-150, INACTIVA
    static final String LAURA_EMBARGADA = "0012000058"; // C-104, EMBARGADA
    static final String TUBOS = "0012004410";     // C-301, 15.000.000

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    ResultActions transferir(String cliente, String origen, String destino, long monto) throws Exception {
        return transferir(cliente, null, """
                {"cuentaOrigen":"%s","cuentaDestino":"%s","monto":%d,"descripcion":"Pago factura 118"}
                """.formatted(origen, destino, monto));
    }

    ResultActions transferir(String cliente, String clave, String cuerpo) throws Exception {
        var req = post("/transferencias").contentType(MediaType.APPLICATION_JSON).content(cuerpo);
        if (cliente != null) req.with(cliente(cliente));
        if (clave != null) req.header("Idempotency-Key", clave);
        return mvc.perform(req);
    }

    /** JWT con sub=cliente + cabecera X-Cliente-Id del contrato (deben coincidir). */
    static RequestPostProcessor cliente(String id) {
        return req -> {
            req.addHeader("X-Cliente-Id", id);
            return jwt().jwt(j -> j.subject(id)).postProcessRequest(req);
        };
    }

    long saldo(String cuenta) {
        return jdbc.queryForObject("SELECT saldo FROM cuenta WHERE numero = ?", Long.class, cuenta);
    }

    @Nested
    class Exitosas {

        @Test
        void debitaMontoMasGmfYAcreditaSoloElMonto() throws Exception {
            transferir("C-118", ANDRES, TUBOS, 200_000)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.estado").value("EXITOSA"))
                    .andExpect(jsonPath("$.monto").value(200_000))
                    .andExpect(jsonPath("$.gmf").value(800))
                    .andExpect(jsonPath("$.saldoOrigen").value(803_200))
                    .andExpect(jsonPath("$.id").isNotEmpty())
                    .andExpect(jsonPath("$.fecha").isNotEmpty());
            assertThat(saldo(TUBOS)).isEqualTo(15_200_000);
        }

        @Test
        void saldoExactoConGmfDejaLaCuentaEnCero() throws Exception {
            // 1.000.000 + GMF 4.000 = 1.004.000 = saldo de Andrés
            transferir("C-118", ANDRES, TUBOS, 1_000_000)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.saldoOrigen").value(0));
        }

        @Test
        void cuentaExentaTransfiereTodoSuSaldoSinGmf() throws Exception {
            transferir("C-104", LAURA, TUBOS, 2_000_000)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.gmf").value(0))
                    .andExpect(jsonPath("$.saldoOrigen").value(0));
        }

        @Test
        void cuentaEmbargadaPuedeRecibir() throws Exception {
            transferir("C-118", ANDRES, LAURA_EMBARGADA, 1_000).andExpect(status().isCreated());
            assertThat(saldo(LAURA_EMBARGADA)).isEqualTo(7_801_000);
        }
    }

    @Nested
    class Rechazadas {

        @Test
        void saldoInsuficientePorElGmf() throws Exception {
            // 1.000.001 + GMF 4.001 = 1.004.002 > 1.004.000
            transferir("C-118", ANDRES, TUBOS, 1_000_001)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.estado").value("RECHAZADA"))
                    .andExpect(jsonPath("$.motivo").value("SALDO_INSUFICIENTE"));
            assertThat(saldo(ANDRES)).isEqualTo(1_004_000);
        }

        @Test
        void limiteDiarioSeAlcanzaConElTopeExacto() throws Exception {
            transferir("C-301", TUBOS, ANDRES, 5_000_000).andExpect(status().isCreated());
            transferir("C-301", TUBOS, ANDRES, 1_000)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.motivo").value("LIMITE_DIARIO"));
        }

        @Test
        void limiteDiarioSumaVariasTransferencias() throws Exception {
            transferir("C-301", TUBOS, ANDRES, 3_000_000).andExpect(status().isCreated());
            transferir("C-301", TUBOS, ANDRES, 2_000_001)
                    .andExpect(jsonPath("$.motivo").value("LIMITE_DIARIO"));
            transferir("C-301", TUBOS, ANDRES, 2_000_000).andExpect(status().isCreated());
        }

        @Test
        void cuentaEmbargadaNoPuedeDebitar() throws Exception {
            transferir("C-104", LAURA_EMBARGADA, TUBOS, 1_000)
                    .andExpect(jsonPath("$.motivo").value("CUENTA_NO_OPERA"));
        }

        @Test
        void cuentaInactivaNoPuedeDebitar() throws Exception {
            transferir("C-150", FERRETERIA, TUBOS, 1_000)
                    .andExpect(jsonPath("$.motivo").value("CUENTA_NO_OPERA"));
        }

        @Test
        void cuentaInactivaNoPuedeRecibir() throws Exception {
            transferir("C-118", ANDRES, FERRETERIA, 1_000)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.motivo").value("CUENTA_NO_OPERA"));
        }

        @Test
        void mismaCuenta() throws Exception {
            transferir("C-118", ANDRES, ANDRES, 1_000).andExpect(jsonPath("$.motivo").value("MISMA_CUENTA"));
        }

        @Test
        void destinoInexistente() throws Exception {
            transferir("C-118", ANDRES, "0012999999", 1_000)
                    .andExpect(jsonPath("$.motivo").value("CUENTA_INEXISTENTE"));
        }

        @Test
        void todoRechazoQuedaRegistradoConSuMotivo() throws Exception {
            transferir("C-118", ANDRES, "0012999999", 1_000);
            Integer registrados = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM transferencia WHERE estado = 'RECHAZADA' AND motivo = 'CUENTA_INEXISTENTE'",
                    Integer.class);
            assertThat(registrados).isEqualTo(1);
        }
    }

    @Nested
    class Autorizacion {

        @Test
        void origenDeOtroClienteResponde403YQuedaRegistrado() throws Exception {
            transferir("C-118", LAURA, TUBOS, 1_000)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("NO_AUTORIZADO"));
            assertThat(saldo(LAURA)).isEqualTo(2_000_000);
            assertThat(jdbc.queryForObject(
                    "SELECT COUNT(*) FROM transferencia WHERE motivo = 'ORIGEN_NO_AUTORIZADO'", Integer.class))
                    .isEqualTo(1);
        }

        @Test
        void origenInexistenteResponde403SinRevelarQueNoExiste() throws Exception {
            transferir("C-118", "0012999999", TUBOS, 1_000).andExpect(status().isForbidden());
        }

        @Test
        void sinTokenResponde401AunqueTraigaLaCabecera() throws Exception {
            mvc.perform(get("/cuentas").header("X-Cliente-Id", "C-118"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        }

        @Test
        void tokenDeOtroClienteQueLaCabeceraResponde403() throws Exception {
            mvc.perform(get("/cuentas").header("X-Cliente-Id", "C-118").with(jwt().jwt(j -> j.subject("C-233"))))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("NO_AUTORIZADO"));
        }

        @Test
        void tokenValidoSinCabeceraResponde401() throws Exception {
            mvc.perform(get("/cuentas").with(jwt().jwt(j -> j.subject("C-118"))))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void emisorDeDesarrolloEntregaUnTokenQueLaApiAcepta() throws Exception {
            String cuerpo = mvc.perform(post("/auth/token").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"clienteId\":\"C-118\"}"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            String token = JsonPath.read(cuerpo, "$.accessToken");
            mvc.perform(get("/cuentas").header("Authorization", "Bearer " + token).header("X-Cliente-Id", "C-118"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].numero").value("0012000033"));
            mvc.perform(get("/cuentas").header("Authorization", "Bearer " + token + "x").header("X-Cliente-Id", "C-118"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void sinClienteResponde401() throws Exception {
            transferir(null, ANDRES, TUBOS, 1_000)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        }
    }

    @Nested
    class Formato {

        @ParameterizedTest(name = "400 con {0}")
        @ValueSource(strings = {
                "{\"cuentaOrigen\":\"0012000033\",\"cuentaDestino\":\"0012004410\",\"monto\":999}",
                "{\"cuentaOrigen\":\"0012000033\",\"cuentaDestino\":\"0012004410\",\"monto\":5000001}",
                "{\"cuentaOrigen\":\"0012000033\",\"cuentaDestino\":\"0012004410\",\"monto\":1000.5}",
                "{\"cuentaOrigen\":\"0012000033\",\"cuentaDestino\":\"0012004410\"}",
                "{\"cuentaOrigen\":\"001200003\",\"cuentaDestino\":\"0012004410\",\"monto\":1000}",
                "{\"cuentaOrigen\":\"0012000033\",\"cuentaDestino\":\"00120044AB\",\"monto\":1000}",
                "{\"cuentaOrigen\":\"0012000033\",\"cuentaDestino\":\"0012004410\",\"monto\":1000,\"descripcion\":\"1234567890123456789012345678901234567890123456789012345678901\"}",
                "{\"cuentaOrigen\":\"0012000033\",\"cuentaDestino\":\"0012004410\",\"monto\":1000,\"descripcion\":\"linea\\nnueva\"}",
                "no es json"
        })
        void formatoInvalidoResponde400YNoSeRegistra(String cuerpo) throws Exception {
            transferir("C-118", null, cuerpo)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("FORMATO_INVALIDO"));
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM transferencia", Integer.class)).isZero();
        }

        @Test
        void montosEnLosBordesDelFormatoSonValidos() throws Exception {
            transferir("C-301", TUBOS, ANDRES, 1_000).andExpect(status().isCreated());
            transferir("C-118", ANDRES, TUBOS, 1_000).andExpect(status().isCreated());
        }

        @Test
        void descripcionDe60CaracteresConTildesEsValida() throws Exception {
            String sesenta = "Pago de la factura número 118 del acueducto, mes de octubre.";
            assertThat(sesenta).hasSize(60);
            transferir("C-118", null, """
                    {"cuentaOrigen":"%s","cuentaDestino":"%s","monto":1000,"descripcion":"%s"}
                    """.formatted(ANDRES, TUBOS, sesenta)).andExpect(status().isCreated());
        }
    }

    @Nested
    class Idempotencia {

        @Test
        void reintentoConLaMismaClaveNoDuplicaElDebito() throws Exception {
            String cuerpo = """
                    {"cuentaOrigen":"%s","cuentaDestino":"%s","monto":200000}
                    """.formatted(ANDRES, TUBOS);
            String primera = transferir("C-118", "clave-incidente-01", cuerpo)
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            String segunda = transferir("C-118", "clave-incidente-01", cuerpo)
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

            assertThat(JsonPath.<String>read(segunda, "$.id")).isEqualTo(JsonPath.read(primera, "$.id"));
            assertThat(saldo(ANDRES)).isEqualTo(803_200);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM transferencia", Integer.class)).isEqualTo(1);
        }

        @Test
        void sinClaveCadaSolicitudEsUnaOperacionNueva() throws Exception {
            transferir("C-118", ANDRES, TUBOS, 1_000).andExpect(status().isCreated());
            transferir("C-118", ANDRES, TUBOS, 1_000).andExpect(status().isCreated());
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM transferencia", Integer.class)).isEqualTo(2);
        }
    }

    @Nested
    class Listado {

        @Test
        void muestraEnviadasYRecibidasConContraparteEnmascarada() throws Exception {
            transferir("C-118", ANDRES, TUBOS, 200_000).andExpect(status().isCreated());

            mvc.perform(get("/cuentas/{n}/transferencias", ANDRES).with(cliente("C-118")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].sentido").value("ENVIADA"))
                    .andExpect(jsonPath("$.items[0].contraparte").value("XXXXXX4410"))
                    .andExpect(jsonPath("$.items[0].gmf").value(800))
                    .andExpect(jsonPath("$.siguienteCursor").doesNotExist());

            mvc.perform(get("/cuentas/{n}/transferencias", TUBOS).with(cliente("C-301")))
                    .andExpect(jsonPath("$.items[0].sentido").value("RECIBIDA"))
                    .andExpect(jsonPath("$.items[0].contraparte").value("XXXXXX0033"))
                    .andExpect(jsonPath("$.items[0].gmf").value(0));
        }

        @Test
        void paginaPorCursorSinRepetirElementos() throws Exception {
            for (int i = 0; i < 3; i++) {
                transferir("C-118", ANDRES, TUBOS, 1_000 + i).andExpect(status().isCreated());
            }
            String p1 = mvc.perform(get("/cuentas/{n}/transferencias", ANDRES)
                            .with(cliente("C-118")).param("limite", "2"))
                    .andExpect(jsonPath("$.items.length()").value(2))
                    .andReturn().getResponse().getContentAsString();
            String cursor = JsonPath.read(p1, "$.siguienteCursor");
            assertThat(cursor).isNotBlank();

            mvc.perform(get("/cuentas/{n}/transferencias", ANDRES)
                            .with(cliente("C-118")).param("limite", "2").param("cursor", cursor))
                    .andExpect(jsonPath("$.items.length()").value(1))
                    .andExpect(jsonPath("$.siguienteCursor").doesNotExist());
        }

        @Test
        void cuentaAjenaResponde403() throws Exception {
            mvc.perform(get("/cuentas/{n}/transferencias", TUBOS).with(cliente("C-118")))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("NO_AUTORIZADO"));
        }

        @Test
        void noMuestraAlDuenoIntentosNoAutorizadosDeTerceros() throws Exception {
            transferir("C-118", LAURA, TUBOS, 1_000).andExpect(status().isForbidden());
            mvc.perform(get("/cuentas/{n}/transferencias", LAURA).with(cliente("C-104")))
                    .andExpect(jsonPath("$.items.length()").value(0));
        }

        @Test
        void limiteFueraDeRangoResponde400() throws Exception {
            mvc.perform(get("/cuentas/{n}/transferencias", ANDRES)
                            .with(cliente("C-118")).param("limite", "51"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void cuentasDelClienteParaElSelector() throws Exception {
            mvc.perform(get("/cuentas").with(cliente("C-104")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].numero").value(LAURA))
                    .andExpect(jsonPath("$[0].exentaGmf").value(true));
        }
    }
}
