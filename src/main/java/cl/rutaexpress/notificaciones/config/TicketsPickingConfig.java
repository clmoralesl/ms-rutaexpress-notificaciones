package cl.rutaexpress.notificaciones.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(PropiedadesTicketsPicking.class)
public class TicketsPickingConfig {
}
