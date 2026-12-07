package co.bancoandino.transferencias.infraestructura.entrada.rest;

import java.time.Duration;
import java.time.Instant;

import javax.crypto.SecretKey;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import co.bancoandino.transferencias.infraestructura.config.SeguridadConfig;

/**
 * Emisor de tokens SOLO PARA DESARROLLO (sustituye al IdP, que el enunciado no incluye).
 * Se activa con {@code app.jwt.emisor-dev=true}; en producción va en false y los tokens los emite el IdP.
 * No pide contraseña: cualquiera que lo alcance obtiene un token, por eso nunca debe habilitarse fuera de local.
 */
@RestController
@ConditionalOnProperty(name = "app.jwt.emisor-dev", havingValue = "true")
class TokenDesarrolloController {

    record SolicitudToken(@NotNull @Pattern(regexp = "C-\\d{3,7}") String clienteId) {
    }

    record TokenResponse(String accessToken, String tokenType, long expiresIn) {
    }

    private final JwtEncoder encoder;
    private final String emisor;
    private final Duration vigencia;

    TokenDesarrolloController(SecretKey clave,
                              @Value("${app.jwt.emisor}") String emisor,
                              @Value("${app.jwt.vigencia:PT15M}") Duration vigencia) {
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(clave));
        this.emisor = emisor;
        this.vigencia = vigencia;
    }

    @PostMapping(SeguridadConfig.RUTA_TOKEN_DEV)
    TokenResponse emitir(@Valid @RequestBody SolicitudToken s) {
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(emisor)
                .subject(s.clienteId())
                .issuedAt(ahora)
                .expiresAt(ahora.plus(vigencia))
                .claim("scope", "transferencias")
                .build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new TokenResponse(token, "Bearer", vigencia.toSeconds());
    }
}
