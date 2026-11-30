package cl.rutaexpress.notificaciones.config;

import org.springframework.boot.autoconfigure.mail.MailProperties;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Valida al arrancar que la configuracion SMTP sea coherente (Issue #133).
 * Los mensajes nombran variables de entorno y nunca incluyen valores.
 */
public final class ValidadorConfiguracionSmtp {

    static final String VAR_HOST = "SPRING_MAIL_HOST";
    static final String VAR_USUARIO = "SPRING_MAIL_USERNAME";
    static final String VAR_CONTRASENA = "SPRING_MAIL_PASSWORD";
    static final String VAR_AUTH = "RUTAEXPRESS_CORREO_SMTP_AUTH";
    static final String VAR_STARTTLS = "RUTAEXPRESS_CORREO_SMTP_STARTTLS";
    static final String VAR_REMITENTE = "RUTAEXPRESS_CORREO_REMITENTE";

    private ValidadorConfiguracionSmtp() {
    }

    public static void validar(MailProperties mail, String remitente) {
        List<String> errores = new ArrayList<>();
        if (vacio(mail.getHost())) {
            errores.add(VAR_HOST + " no puede estar vacia");
        }
        boolean auth = booleano(mail, "mail.smtp.auth", VAR_AUTH, errores);
        boolean starttls = booleano(mail, "mail.smtp.starttls.enable", VAR_STARTTLS, errores)
                & booleano(mail, "mail.smtp.starttls.required", VAR_STARTTLS, errores);
        if (auth) {
            if (vacio(mail.getUsername())) {
                errores.add(VAR_USUARIO + " es obligatoria con " + VAR_AUTH + "=true");
            }
            if (vacio(mail.getPassword())) {
                errores.add(VAR_CONTRASENA + " es obligatoria con " + VAR_AUTH + "=true");
            }
            if (!starttls) {
                errores.add(VAR_STARTTLS + " debe ser true con " + VAR_AUTH + "=true (la contrasena no viaja sin cifrar)");
            }
            String usuario = mail.getUsername();
            if (!vacio(usuario) && usuario.contains("@")
                    && (remitente == null || !usuario.strip().equalsIgnoreCase(remitente.strip()))) {
                errores.add(VAR_REMITENTE + " debe ser la misma cuenta que " + VAR_USUARIO + " con " + VAR_AUTH + "=true");
            }
        }
        if (!errores.isEmpty()) {
            throw new IllegalStateException("Configuracion SMTP invalida: " + String.join("; ", new LinkedHashSet<>(errores)));
        }
    }

    private static boolean booleano(MailProperties mail, String clave, String variable, List<String> errores) {
        String valor = mail.getProperties().get(clave);
        if (valor == null) {
            return false;
        }
        String normalizado = valor.toLowerCase(Locale.ROOT);
        if (!normalizado.equals("true") && !normalizado.equals("false")) {
            errores.add(variable + " debe ser true o false");
            return false;
        }
        return normalizado.equals("true");
    }

    private static boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
