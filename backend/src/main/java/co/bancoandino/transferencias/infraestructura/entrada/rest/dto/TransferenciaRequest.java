package co.bancoandino.transferencias.infraestructura.entrada.rest.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Cuerpo de POST /transferencias. Validación de formato (sección 4.2); las reglas de negocio van en el dominio.
 * Las cifras son las de {@code ReglasTransferencia} (las anotaciones exigen constantes literales).
 */
public record TransferenciaRequest(
        @NotNull(message = "La cuenta origen es obligatoria")
        @Pattern(regexp = "\\d{10}", message = "La cuenta origen debe tener 10 dígitos")
        String cuentaOrigen,

        @NotNull(message = "La cuenta destino es obligatoria")
        @Pattern(regexp = "\\d{10}", message = "La cuenta destino debe tener 10 dígitos")
        String cuentaDestino,

        @NotNull(message = "El monto es obligatorio")
        @Min(value = 1_000, message = "El monto mínimo es 1000")
        @Max(value = 5_000_000, message = "El monto máximo es 5000000")
        Long monto,

        @Size(max = 60, message = "La descripción admite máximo 60 caracteres")
        @Pattern(regexp = "[^\\p{Cc}\\p{Cf}]*", message = "La descripción solo admite caracteres imprimibles")
        String descripcion) {
}
