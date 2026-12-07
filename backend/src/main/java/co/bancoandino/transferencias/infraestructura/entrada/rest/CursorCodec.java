package co.bancoandino.transferencias.infraestructura.entrada.rest;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

import co.bancoandino.transferencias.dominio.modelo.PaginaMovimientos.Cursor;

/**
 * Codifica el cursor de paginación como texto opaco (Base64 URL de "epochMillis|id").
 * Así el cliente no depende de su formato interno.
 */
final class CursorCodec {

    private CursorCodec() {
    }

    static String codificar(Cursor cursor) {
        if (cursor == null) {
            return null;
        }
        String plano = cursor.fecha().toEpochMilli() + "|" + cursor.id();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(plano.getBytes(StandardCharsets.UTF_8));
    }

    /** @throws IllegalArgumentException si el cursor no tiene el formato esperado */
    static Cursor decodificar(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String plano = new String(Base64.getUrlDecoder().decode(texto), StandardCharsets.UTF_8);
        String[] partes = plano.split("\\|", 2);
        if (partes.length != 2 || partes[1].isBlank()) {
            throw new IllegalArgumentException("Cursor inválido");
        }
        return new Cursor(Instant.ofEpochMilli(Long.parseLong(partes[0])), partes[1]);
    }
}
