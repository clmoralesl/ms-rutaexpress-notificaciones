package cl.rutaexpress.notificaciones.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "rutaexpress.tickets-picking")
public record PropiedadesTicketsPicking(
        @NotNull @Valid Cache cache
) {
    public record Cache(
            @Positive long maximo,
            @NotNull Duration duracion
    ) {}
}
