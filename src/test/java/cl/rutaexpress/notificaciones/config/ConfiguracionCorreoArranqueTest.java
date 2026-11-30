package cl.rutaexpress.notificaciones.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.mail.MailSenderAutoConfiguration;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.env.PropertiesPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.io.FileSystemResource;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.io.IOException;
import java.io.UncheckedIOException;

import static org.assertj.core.api.Assertions.assertThat;

class ConfiguracionCorreoArranqueTest {

    private static final String CUENTA = "cuenta.proyecto@gmail.com";
    private static final String CLAVE = "clave-secreta-de-prueba";

    private final ApplicationContextRunner corredor = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class, ValidationAutoConfiguration.class))
            .withUserConfiguration(CorreoConfig.class)
            .withInitializer(ctx -> {
                try {
                    ctx.getEnvironment().getPropertySources().addLast(new PropertiesPropertySourceLoader()
                            .load("principal", new FileSystemResource("src/main/resources/application.properties")).get(0));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            })
            .withPropertyValues("RUTAEXPRESS_URL_PUBLICA=http://localhost:4200");

    private static final String[] GMAIL = {
            "SPRING_MAIL_HOST=smtp.gmail.com", "SPRING_MAIL_PORT=587",
            "SPRING_MAIL_USERNAME=" + CUENTA, "SPRING_MAIL_PASSWORD=" + CLAVE,
            "RUTAEXPRESS_CORREO_SMTP_AUTH=true", "RUTAEXPRESS_CORREO_SMTP_STARTTLS=true",
            "RUTAEXPRESS_CORREO_REMITENTE=" + CUENTA};

    @Test
    void sinVariablesNuevasUsaMailpitSinAutenticacion() {
        corredor.withPropertyValues("RUTAEXPRESS_CORREO_SMTP_HOST_DEFECTO=rutaexpress-mailpit",
                        "RUTAEXPRESS_CORREO_SMTP_PUERTO_DEFECTO=1025")
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    JavaMailSenderImpl s = ctx.getBean(JavaMailSenderImpl.class);
                    assertThat(s.getHost()).isEqualTo("rutaexpress-mailpit");
                    assertThat(s.getPort()).isEqualTo(1025);
                    assertThat(s.getJavaMailProperties().getProperty("mail.smtp.auth")).isEqualTo("false");
                    assertThat(s.getJavaMailProperties().getProperty("mail.smtp.starttls.required")).isEqualTo("false");
                });
    }

    @Test
    void fueraDeDockerUsaMailpitLocal() {
        corredor.run(ctx -> {
            assertThat(ctx).hasNotFailed();
            JavaMailSenderImpl s = ctx.getBean(JavaMailSenderImpl.class);
            assertThat(s.getHost()).isEqualTo("localhost");
            assertThat(s.getPort()).isEqualTo(1025);
        });
    }

    @Test
    void modoGmailCompletoArranca() {
        corredor.withPropertyValues("RUTAEXPRESS_CORREO_SMTP_HOST_DEFECTO=rutaexpress-mailpit")
                .withPropertyValues(GMAIL)
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    JavaMailSenderImpl s = ctx.getBean(JavaMailSenderImpl.class);
                    assertThat(s.getHost()).isEqualTo("smtp.gmail.com");
                    assertThat(s.getPort()).isEqualTo(587);
                    assertThat(s.getJavaMailProperties().getProperty("mail.smtp.auth")).isEqualTo("true");
                    assertThat(s.getJavaMailProperties().getProperty("mail.smtp.starttls.enable")).isEqualTo("true");
                    assertThat(s.getJavaMailProperties().getProperty("mail.smtp.starttls.required")).isEqualTo("true");
                });
    }

    @Test
    void autenticacionSinContrasenaNoArranca() {
        corredor.withPropertyValues(GMAIL).withPropertyValues("SPRING_MAIL_PASSWORD=")
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    Throwable raiz = NestedExceptionUtils.getMostSpecificCause(ctx.getStartupFailure());
                    assertThat(raiz).isInstanceOf(IllegalStateException.class);
                    assertThat(raiz.getMessage()).contains("SPRING_MAIL_PASSWORD").doesNotContain(CUENTA);
                });
    }

    @Test
    void remitentePorDefectoConGmailNoArrancaNiMuestraLaClave() {
        corredor.withPropertyValues(GMAIL).withPropertyValues("RUTAEXPRESS_CORREO_REMITENTE=no-responder@rutaexpress.cl")
                .run(ctx -> {
                    assertThat(ctx).hasFailed();
                    Throwable raiz = NestedExceptionUtils.getMostSpecificCause(ctx.getStartupFailure());
                    assertThat(raiz.getMessage()).contains("RUTAEXPRESS_CORREO_REMITENTE").doesNotContain(CLAVE);
                });
    }
}
