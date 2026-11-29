package cl.rutaexpress.notificaciones.service;

import cl.rutaexpress.notificaciones.config.PropiedadesCorreo;
import cl.rutaexpress.notificaciones.dto.MensajeEnvelope;
import cl.rutaexpress.notificaciones.dto.NotificacionEmailPayload;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

@Service
public class NotificacionEmailService {

    private static final Logger log = LoggerFactory.getLogger(NotificacionEmailService.class);

    private final JavaMailSender mailSender;
    private final PlantillaCorreo plantilla;
    private final RegistroCorreosEnviados registro;
    private final PropiedadesCorreo propiedades;

    public NotificacionEmailService(JavaMailSender mailSender,
                                    PlantillaCorreo plantilla,
                                    RegistroCorreosEnviados registro,
                                    PropiedadesCorreo propiedades) {
        this.mailSender = mailSender;
        this.plantilla = plantilla;
        this.registro = registro;
        this.propiedades = propiedades;
    }

    public void procesarNotificacionEmail(MensajeEnvelope<NotificacionEmailPayload> envelope) {
        NotificacionEmailPayload datos = envelope.datos();
        if (datos == null || datos.codigoSeguimiento() == null || envelope.eventoId() == null || envelope.eventoId().isBlank()) {
            throw new IllegalArgumentException("Payload de correo invalido o vacio");
        }
        Set<String> destinatarios = destinatarios(datos);
        if (destinatarios.isEmpty()) {
            log.info("Notificacion sin destinatarios; no se envia correo: eventoId={}, codigo={}, estado={}",
                    envelope.eventoId(), datos.codigoSeguimiento(), datos.estado());
            return;
        }
        PlantillaCorreo.Contenido contenido = plantilla.construir(datos.estado(), datos.codigoSeguimiento());
        for (String direccion : destinatarios) {
            if (registro.yaEnviado(envelope.eventoId(), direccion)) {
                log.info("Correo ya enviado; se omite: eventoId={}, destinatario={}", envelope.eventoId(), EnmascaradorCorreo.enmascarar(direccion));
                continue;
            }
            SimpleMailMessage correo = new SimpleMailMessage();
            correo.setFrom(propiedades.remitente());
            correo.setTo(direccion);
            correo.setSubject(contenido.asunto());
            correo.setText(contenido.cuerpo());
            mailSender.send(correo);
            registro.marcarEnviado(envelope.eventoId(), direccion);
            log.info("Correo enviado: eventoId={}, codigo={}, estado={}, destinatario={}", envelope.eventoId(),
                    datos.codigoSeguimiento(), datos.estado(), EnmascaradorCorreo.enmascarar(direccion));
        }
    }

    private static Set<String> destinatarios(NotificacionEmailPayload datos) {
        Set<String> resultado = new LinkedHashSet<>();
        for (String crudo : Arrays.asList(datos.emailRemitente(), datos.emailDestinatario())) {
            if (crudo == null || crudo.isBlank()) {
                continue;
            }
            String direccion = crudo.strip().toLowerCase(Locale.ROOT);
            try {
                if (!direccion.equals(new InternetAddress(direccion, true).getAddress())) {
                    throw new IllegalArgumentException("Direccion de correo no valida en el mensaje");
                }
            } catch (AddressException e) {
                throw new IllegalArgumentException("Direccion de correo no valida en el mensaje");
            }
            resultado.add(direccion);
        }
        return resultado;
    }
}
