package co.bancoandino.transferencias.infraestructura.entrada.rest;

import java.util.List;

import jakarta.validation.constraints.Pattern;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import co.bancoandino.transferencias.aplicacion.puerto.entrada.ConsultarCuentasUseCase;
import co.bancoandino.transferencias.infraestructura.entrada.rest.dto.Respuestas;

/** Cuentas propias del cliente, para elegir la cuenta origen en la pantalla Transferir. */
@RestController
class CuentaController {

    private final ConsultarCuentasUseCase consultar;

    CuentaController(ConsultarCuentasUseCase consultar) {
        this.consultar = consultar;
    }

    @GetMapping("/cuentas")
    List<Respuestas.CuentaResponse> cuentas(
            @RequestHeader(TransferenciaController.CLIENTE)
            @Pattern(regexp = TransferenciaController.PATRON_CLIENTE) String clienteId) {
        return consultar.deCliente(clienteId).stream().map(Respuestas.CuentaResponse::de).toList();
    }
}
