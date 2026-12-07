package co.bancoandino.transferencias.infraestructura.entrada.rest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import co.bancoandino.transferencias.aplicacion.puerto.entrada.ConsultarMovimientosUseCase;
import co.bancoandino.transferencias.aplicacion.puerto.entrada.RealizarTransferenciaUseCase;
import co.bancoandino.transferencias.aplicacion.puerto.entrada.RealizarTransferenciaUseCase.SolicitudTransferencia;
import co.bancoandino.transferencias.dominio.modelo.Enmascarador;
import co.bancoandino.transferencias.dominio.modelo.PaginaMovimientos;
import co.bancoandino.transferencias.dominio.modelo.Transferencia;
import co.bancoandino.transferencias.infraestructura.entrada.rest.dto.Respuestas;
import co.bancoandino.transferencias.infraestructura.entrada.rest.dto.TransferenciaRequest;

@RestController
class TransferenciaController {

    static final String CLIENTE = "X-Cliente-Id";
    static final String IDEMPOTENCIA = "Idempotency-Key";
    static final String PATRON_CLIENTE = "C-\\d{3,7}";

    private static final Logger log = LoggerFactory.getLogger(TransferenciaController.class);

    private final RealizarTransferenciaUseCase realizar;
    private final ConsultarMovimientosUseCase consultar;

    TransferenciaController(RealizarTransferenciaUseCase realizar, ConsultarMovimientosUseCase consultar) {
        this.realizar = realizar;
        this.consultar = consultar;
    }

    @PostMapping("/transferencias")
    ResponseEntity<?> transferir(
            @RequestHeader(CLIENTE) @Pattern(regexp = PATRON_CLIENTE) String clienteId,
            @RequestHeader(value = IDEMPOTENCIA, required = false)
            @Pattern(regexp = "[A-Za-z0-9-]{8,64}", message = "Idempotency-Key inválida") String idempotencyKey,
            @Valid @RequestBody TransferenciaRequest req) {

        Transferencia t = realizar.ejecutar(new SolicitudTransferencia(clienteId, req.cuentaOrigen(),
                req.cuentaDestino(), req.monto(), req.descripcion(), idempotencyKey));

        // Registro sin números de cuenta completos ni descripción (puede contener datos personales).
        log.info("transferencia id={} cliente={} origen={} destino={} monto={} estado={} motivo={}",
                t.id(), clienteId, Enmascarador.cuenta(t.cuentaOrigen()), Enmascarador.cuenta(t.cuentaDestino()),
                t.monto(), t.estado(), t.motivo());

        if (t.esExitosa()) {
            return ResponseEntity.status(HttpStatus.CREATED).body(Respuestas.TransferenciaExitosa.de(t));
        }
        if (t.esNoAutorizada()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(ManejadorErrores.NO_AUTORIZADO);
        }
        return ResponseEntity.status(422).body(Respuestas.TransferenciaRechazada.de(t));
    }

    @GetMapping("/cuentas/{numero}/transferencias")
    Respuestas.PaginaResponse movimientos(
            @RequestHeader(CLIENTE) @Pattern(regexp = PATRON_CLIENTE) String clienteId,
            @PathVariable @Pattern(regexp = "\\d{10}") String numero,
            @RequestParam(defaultValue = "" + ConsultarMovimientosUseCase.LIMITE_POR_DEFECTO)
            @Min(1) @Max(ConsultarMovimientosUseCase.LIMITE_MAXIMO) int limite,
            @RequestParam(required = false) String cursor) {

        PaginaMovimientos pagina = consultar.consultar(clienteId, numero, CursorCodec.decodificar(cursor), limite);
        return new Respuestas.PaginaResponse(
                pagina.items().stream().map(Respuestas.MovimientoResponse::de).toList(),
                CursorCodec.codificar(pagina.siguiente()));
    }
}
