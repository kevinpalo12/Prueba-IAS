package co.bancoandino.transferencias.infraestructura.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** CORS restringido al origen del frontend; nunca "*". */
@Configuration
class WebConfig implements WebMvcConfigurer {

    private final String origenPermitido;

    WebConfig(@Value("${app.cors.allowed-origin}") String origenPermitido) {
        this.origenPermitido = origenPermitido;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins(origenPermitido)
                .allowedMethods("GET", "POST")
                .allowedHeaders("Content-Type", "X-Cliente-Id", "Idempotency-Key");
    }
}
