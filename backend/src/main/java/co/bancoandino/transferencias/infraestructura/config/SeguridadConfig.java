package co.bancoandino.transferencias.infraestructura.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * OAuth2 Resource Server con JWT.
 * <ul>
 *   <li>Toda petición (salvo el emisor de desarrollo) exige {@code Authorization: Bearer <jwt>} válido:
 *       firma, expiración y emisor.</li>
 *   <li>La cabecera {@code X-Cliente-Id} del contrato se mantiene y debe coincidir con el {@code sub} del token:
 *       el token autentica, la cabecera declara en nombre de quién se opera. Si no coinciden → 403.</li>
 * </ul>
 * En producción el token lo emite el IdP del banco (RS256): se reemplaza el decodificador por
 * {@code spring.security.oauth2.resourceserver.jwt.issuer-uri} y se apaga el emisor de desarrollo.
 */
@Configuration
public class SeguridadConfig {

    public static final String CABECERA_CLIENTE = "X-Cliente-Id";
    public static final String RUTA_TOKEN_DEV = "/auth/token";

    @Bean
    SecretKey claveJwt(@Value("${app.jwt.secreto}") String secreto) {
        byte[] bytes = secreto.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("app.jwt.secreto debe tener al menos 256 bits (32 bytes)");
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey clave, @Value("${app.jwt.emisor}") String emisor) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(clave).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(emisor));
        return decoder;
    }

    @Bean
    SecurityFilterChain seguridad(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable()) // API sin cookies: el token viaja en la cabecera, no aplica CSRF
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(RUTA_TOKEN_DEV).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint((req, res, e) ->
                                escribirError(res, HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO",
                                        "Falta o es inválido el token de acceso")))
                .exceptionHandling(e -> e.accessDeniedHandler((req, res, ex) ->
                        escribirError(res, HttpStatus.FORBIDDEN, "NO_AUTORIZADO", "Operación no permitida")))
                .addFilterAfter(new ClienteCoincideConToken(), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    CorsConfigurationSource cors(@Value("${app.cors.allowed-origin}") String origenPermitido) {
        CorsConfiguration c = new CorsConfiguration();
        c.setAllowedOrigins(List.of(origenPermitido)); // nunca "*"
        c.setAllowedMethods(List.of("GET", "POST"));
        c.setAllowedHeaders(List.of("Content-Type", "Authorization", CABECERA_CLIENTE, "Idempotency-Key"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", c);
        return source;
    }

    /** Si llega X-Cliente-Id debe ser el mismo cliente del token; si falta, el controlador responde 401. */
    static final class ClienteCoincideConToken extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
                throws ServletException, IOException {
            String cabecera = req.getHeader(CABECERA_CLIENTE);
            if (cabecera != null
                    && SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken t
                    && t.getPrincipal() instanceof Jwt jwt
                    && !cabecera.equals(jwt.getSubject())) {
                escribirError(res, HttpStatus.FORBIDDEN, "NO_AUTORIZADO", "Operación no permitida");
                return;
            }
            chain.doFilter(req, res);
        }
    }

    private static void escribirError(HttpServletResponse res, HttpStatus status, String codigo, String mensaje)
            throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write("{\"codigo\":\"" + codigo + "\",\"mensaje\":\"" + mensaje + "\"}");
    }
}
