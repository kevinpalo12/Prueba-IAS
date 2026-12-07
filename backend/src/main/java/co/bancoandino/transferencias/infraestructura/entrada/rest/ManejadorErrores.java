package co.bancoandino.transferencias.infraestructura.entrada.rest;

import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import co.bancoandino.transferencias.dominio.excepcion.CuentaNoAutorizadaException;
import co.bancoandino.transferencias.infraestructura.entrada.rest.dto.Respuestas.Error;

/** Traduce excepciones a respuestas {"codigo", "mensaje"} sin filtrar detalles internos. */
@RestControllerAdvice
class ManejadorErrores {

    static final Error NO_AUTORIZADO = new Error("NO_AUTORIZADO", "La cuenta no pertenece al cliente");

    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Error> cuerpoInvalido(MethodArgumentNotValidException ex) {
        String detalle = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining("; "));
        return formatoInvalido(detalle);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    ResponseEntity<Error> parametroInvalido(HandlerMethodValidationException ex) {
        boolean esCliente = ex.getParameterValidationResults().stream()
                .anyMatch(r -> TransferenciaController.CLIENTE.equals(r.getMethodParameter().getParameterName())
                        || "clienteId".equals(r.getMethodParameter().getParameterName()));
        if (esCliente) {
            return noAutenticado();
        }
        return formatoInvalido("Parámetros inválidos");
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            IllegalArgumentException.class})
    ResponseEntity<Error> ilegible(Exception ex) {
        return formatoInvalido("La solicitud no tiene un formato válido");
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<Error> cabeceraFaltante(MissingRequestHeaderException ex) {
        if (TransferenciaController.CLIENTE.equals(ex.getHeaderName())) {
            return noAutenticado();
        }
        return formatoInvalido("Falta la cabecera " + ex.getHeaderName());
    }

    @ExceptionHandler(CuentaNoAutorizadaException.class)
    ResponseEntity<Error> noAutorizada() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(NO_AUTORIZADO);
    }

    /** Dos solicitudes simultáneas con la misma Idempotency-Key: la segunda choca con la restricción única. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Error> duplicada() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new Error("SOLICITUD_EN_PROCESO", "La operación ya se está procesando; consulta el listado"));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Error> inesperado(Exception ex) {
        log.error("Error no controlado", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new Error("ERROR_INTERNO", "No pudimos procesar la solicitud"));
    }

    private static ResponseEntity<Error> formatoInvalido(String mensaje) {
        return ResponseEntity.badRequest().body(new Error("FORMATO_INVALIDO", mensaje));
    }

    private static ResponseEntity<Error> noAutenticado() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new Error("NO_AUTENTICADO", "Falta o es inválida la cabecera X-Cliente-Id"));
    }
}
