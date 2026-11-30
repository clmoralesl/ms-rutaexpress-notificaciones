package cl.rutaexpress.notificaciones.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.mail.MailProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowable;

class ValidadorConfiguracionSmtpTest {

    private static final String CUENTA = "cuenta.proyecto@gmail.com";
    private static final String CLAVE = "clave-secreta-de-prueba";

    private static MailProperties mailpit() {
        MailProperties m = new MailProperties();
        m.setHost("rutaexpress-mailpit");
        m.setPort(1025);
        m.setUsername("");
        m.setPassword("");
        m.getProperties().put("mail.smtp.auth", "false");
        m.getProperties().put("mail.smtp.starttls.enable", "false");
        m.getProperties().put("mail.smtp.starttls.required", "false");
        return m;
    }

    private static MailProperties gmail() {
        MailProperties m = mailpit();
        m.setHost("smtp.gmail.com");
        m.setPort(587);
        m.setUsername(CUENTA);
        m.setPassword(CLAVE);
        m.getProperties().put("mail.smtp.auth", "true");
        m.getProperties().put("mail.smtp.starttls.enable", "true");
        m.getProperties().put("mail.smtp.starttls.required", "true");
        return m;
    }

    private static String error(MailProperties m, String remitente) {
        Throwable t = catchThrowable(() -> ValidadorConfiguracionSmtp.validar(m, remitente));
        assertThat(t).isInstanceOf(IllegalStateException.class);
        return t.getMessage();
    }

    @Test
    void mailpitSinAutenticacionEsValido() {
        assertThatCode(() -> ValidadorConfiguracionSmtp.validar(mailpit(), "no-responder@rutaexpress.cl")).doesNotThrowAnyException();
    }

    @Test
    void gmailCompletoEsValido() {
        assertThatCode(() -> ValidadorConfiguracionSmtp.validar(gmail(), CUENTA)).doesNotThrowAnyException();
    }

    @Test
    void autenticacionSinContrasenaNombraLaVariable() {
        MailProperties m = gmail();
        m.setPassword("");
        assertThat(error(m, CUENTA)).contains("SPRING_MAIL_PASSWORD").doesNotContain("SPRING_MAIL_USERNAME").doesNotContain(CUENTA);
    }

    @Test
    void autenticacionSinUsuarioNombraLaVariable() {
        MailProperties m = gmail();
        m.setUsername(null);
        assertThat(error(m, CUENTA)).contains("SPRING_MAIL_USERNAME").doesNotContain("SPRING_MAIL_PASSWORD").doesNotContain(CLAVE);
    }

    @Test
    void autenticacionSinCredencialesNombraAmbas() {
        MailProperties m = gmail();
        m.setUsername("");
        m.setPassword("");
        assertThat(error(m, CUENTA)).contains("SPRING_MAIL_USERNAME").contains("SPRING_MAIL_PASSWORD");
    }

    @Test
    void credencialesEnBlancoSeTratanComoVacias() {
        MailProperties m = gmail();
        m.setPassword("   ");
        assertThat(error(m, CUENTA)).contains("SPRING_MAIL_PASSWORD");
    }

    @Test
    void autenticacionSinStarttlsNoSePermite() {
        MailProperties m = gmail();
        m.getProperties().put("mail.smtp.starttls.required", "false");
        assertThat(error(m, CUENTA)).contains("RUTAEXPRESS_CORREO_SMTP_STARTTLS").doesNotContain(CLAVE);
    }

    @Test
    void remitenteDistintoDelUsuarioNoSePermite() {
        assertThat(error(gmail(), "no-responder@rutaexpress.cl"))
                .contains("RUTAEXPRESS_CORREO_REMITENTE").doesNotContain(CLAVE).doesNotContain(CUENTA);
    }

    @Test
    void remitenteIgualSinDistinguirMayusculas() {
        assertThatCode(() -> ValidadorConfiguracionSmtp.validar(gmail(), "Cuenta.Proyecto@Gmail.com")).doesNotThrowAnyException();
    }

    @Test
    void usuarioQueNoEsDireccionNoExigeRemitente() {
        MailProperties m = gmail();
        m.setUsername("AKIAEJEMPLOSES");
        assertThatCode(() -> ValidadorConfiguracionSmtp.validar(m, "no-responder@rutaexpress.cl")).doesNotThrowAnyException();
    }

    @Test
    void sinAutenticacionIgnoraUsuario() {
        MailProperties m = mailpit();
        m.setUsername(CUENTA);
        assertThatCode(() -> ValidadorConfiguracionSmtp.validar(m, "no-responder@rutaexpress.cl")).doesNotThrowAnyException();
    }

    @Test
    void valorNoBooleanoNombraLaVariable() {
        MailProperties m = mailpit();
        m.getProperties().put("mail.smtp.auth", "si");
        assertThat(error(m, "no-responder@rutaexpress.cl")).contains("RUTAEXPRESS_CORREO_SMTP_AUTH");
        MailProperties n = mailpit();
        n.getProperties().put("mail.smtp.starttls.enable", "TRUE ");
        assertThat(error(n, "no-responder@rutaexpress.cl")).contains("RUTAEXPRESS_CORREO_SMTP_STARTTLS");
    }

    @Test
    void hostVacioNombraLaVariable() {
        MailProperties m = mailpit();
        m.setHost("");
        assertThat(error(m, "no-responder@rutaexpress.cl")).contains("SPRING_MAIL_HOST");
    }
}
