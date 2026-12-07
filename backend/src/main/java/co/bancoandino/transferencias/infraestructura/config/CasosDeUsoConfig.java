package co.bancoandino.transferencias.infraestructura.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import co.bancoandino.transferencias.aplicacion.puerto.salida.CuentaRepositorioPort;
import co.bancoandino.transferencias.aplicacion.puerto.salida.TransferenciaRepositorioPort;
import co.bancoandino.transferencias.aplicacion.puerto.entrada.RealizarTransferenciaUseCase;
import co.bancoandino.transferencias.aplicacion.servicio.ConsultasService;
import co.bancoandino.transferencias.aplicacion.servicio.RealizarTransferenciaService;

/**
 * Ensambla la capa de aplicación (Java puro) con los adaptadores de Spring.
 */
@Configuration
class CasosDeUsoConfig {

    @Bean
    Clock reloj() {
        return Clock.systemUTC();
    }

    @Bean
    RealizarTransferenciaUseCase realizarTransferencia(CuentaRepositorioPort cuentas,
                                                       TransferenciaRepositorioPort transferencias,
                                                       Clock reloj,
                                                       PlatformTransactionManager tm) {
        var servicio = new RealizarTransferenciaService(cuentas, transferencias, reloj);
        return new TransaccionalRealizarTransferencia(servicio, new TransactionTemplate(tm));
    }

    @Bean
    ConsultasService consultas(CuentaRepositorioPort cuentas, TransferenciaRepositorioPort transferencias) {
        return new ConsultasService(cuentas, transferencias);
    }
}
