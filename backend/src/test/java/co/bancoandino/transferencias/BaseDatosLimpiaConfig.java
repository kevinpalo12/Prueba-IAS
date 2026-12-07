package co.bancoandino.transferencias;

import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Reconstruye la base de pruebas (clean + migrate) al iniciar el contexto de Spring,
 * para que cada ejecución arranque con el esquema y las cuentas semilla originales.
 */
@TestConfiguration
public class BaseDatosLimpiaConfig {

    @Bean
    FlywayMigrationStrategy cleanMigrate() {
        return flyway -> {
            flyway.clean();
            flyway.migrate();
        };
    }
}
