package cl.rutaexpress.notificaciones.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(PropiedadesCorreo.class)
public class CorreoConfig {

    @Bean
    InitializingBean validacionConfiguracionSmtp(MailProperties mail, PropiedadesCorreo correo) {
        return () -> ValidadorConfiguracionSmtp.validar(mail, correo.remitente());
    }
}
