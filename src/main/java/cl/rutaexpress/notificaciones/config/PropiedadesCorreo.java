package cl.rutaexpress.notificaciones.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "rutaexpress.correo")
public record PropiedadesCorreo(
        @NotBlank @Pattern(regexp = "https?://\\S+") String urlPublica,
        @NotBlank @Email String remitente,
        @NotNull @Valid Idempotencia idempotencia) {
    public record Idempotencia(@Min(1) long maximo, @NotNull Duration duracion) { }
}
