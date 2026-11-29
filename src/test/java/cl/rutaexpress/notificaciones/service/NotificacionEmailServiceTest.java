package cl.rutaexpress.notificaciones.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import cl.rutaexpress.notificaciones.config.PropiedadesCorreo;
import cl.rutaexpress.notificaciones.dto.MensajeEnvelope;
import cl.rutaexpress.notificaciones.dto.NotificacionEmailPayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatcher;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificacionEmailServiceTest {

    @Mock
    private JavaMailSender mailSender;

    private NotificacionEmailService servicio;

    @BeforeEach
    void setUp() {
        PropiedadesCorreo p = new PropiedadesCorreo("http://localhost:4200", "no-responder@rutaexpress.cl",
                new PropiedadesCorreo.Idempotencia(100, Duration.ofHours(24)));
        servicio = new NotificacionEmailService(mailSender, new PlantillaCorreo(p), new RegistroCorreosEnviados(p), p);
    }

    private static MensajeEnvelope<NotificacionEmailPayload> sobre(String eventoId, String estado, String codigo, String rem, String dest) {
        return new MensajeEnvelope<>("EMAIL", eventoId, LocalDateTime.now(), "t", codigo, new NotificacionEmailPayload(
                1L, codigo, "11111111-1", "22222222-2", estado, "a", "m", LocalDateTime.now(), rem, dest));
    }

    private static ArgumentMatcher<SimpleMailMessage> para(String d) {
        return m -> m != null && m.getTo() != null && m.getTo().length > 0 && d.equals(m.getTo()[0]);
    }

    @Test
    void enviaUnCorreoPorDireccion() {
        servicio.procesarNotificacionEmail(sobre("e1", "ACEPTADO", "RTX-1", "rem@correo.cl", "ana@correo.cl"));
        ArgumentCaptor<SimpleMailMessage> c = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, times(2)).send(c.capture());
        assertEquals(List.of("rem@correo.cl", "ana@correo.cl"), c.getAllValues().stream().map(m -> m.getTo()[0]).toList());
        assertTrue(c.getValue().getText().contains("http://localhost:4200/rastreo/RTX-1"));
    }

    @Test
    void mismaDireccionEnviaUnSoloCorreo() {
        servicio.procesarNotificacionEmail(sobre("e1", "ACEPTADO", "RTX-1", " Ana@Correo.cl", "ana@correo.cl"));
        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    void sinCorreosNoEnviaNiFalla() {
        assertDoesNotThrow(() -> servicio.procesarNotificacionEmail(sobre("e1", "ACEPTADO", "RTX-1", null, null)));
        verifyNoInteractions(mailSender);
    }

    @Test
    void duplicadoNoReenvia() {
        var s = sobre("e1", "EN_RUTA", "RTX-1", "rem@correo.cl", "ana@correo.cl");
        servicio.procesarNotificacionEmail(s);
        servicio.procesarNotificacionEmail(s);
        verify(mailSender, times(2)).send(any(SimpleMailMessage.class));
    }

    @Test
    void otroEventoSiEnvia() {
        servicio.procesarNotificacionEmail(sobre("e1", "EN_RUTA", "RTX-1", "rem@correo.cl", null));
        servicio.procesarNotificacionEmail(sobre("e2", "EN_RUTA", "RTX-1", "rem@correo.cl", null));
        verify(mailSender, times(2)).send(any(SimpleMailMessage.class));
    }

    @Test
    void falloEnSegundaNoRepitePrimera() {
        doNothing().when(mailSender).send(argThat(para("rem@correo.cl")));
        doThrow(new MailSendException("caido")).doNothing().when(mailSender).send(argThat(para("ana@correo.cl")));
        var s = sobre("e1", "ENTREGADO", "RTX-1", "rem@correo.cl", "ana@correo.cl");
        assertThrows(MailSendException.class, () -> servicio.procesarNotificacionEmail(s));
        servicio.procesarNotificacionEmail(s);
        verify(mailSender, times(1)).send(argThat(para("rem@correo.cl")));
        verify(mailSender, times(2)).send(argThat(para("ana@correo.cl")));
    }

    static Stream<MensajeEnvelope<NotificacionEmailPayload>> invalidos() {
        return Stream.of(
                sobre("e1", "ACEPTADO", null, "rem@correo.cl", null),
                sobre(null, "ACEPTADO", "RTX-1", "rem@correo.cl", null),
                sobre(" ", "ACEPTADO", "RTX-1", "rem@correo.cl", null),
                sobre("e1", "CANCELADO", "RTX-1", "rem@correo.cl", null),
                sobre("e1", "ACEPTADO", "RTX-1\r\nBcc: x@y.cl", "rem@correo.cl", null),
                sobre("e1", "ACEPTADO", "RTX-1", "rem@correo.cl", "no-es-correo"),
                sobre("e1", "ACEPTADO", "RTX-1", "rem@correo.cl", "a@correo.cl, b@correo.cl"),
                sobre("e1", "ACEPTADO", "RTX-1", "rem@correo.cl", "Ana <ana@correo.cl>")
        );
    }

    @ParameterizedTest
    @MethodSource("invalidos")
    void payloadInvalidoEsPermanenteYNoEnvia(MensajeEnvelope<NotificacionEmailPayload> s) {
        assertThrows(IllegalArgumentException.class, () -> servicio.procesarNotificacionEmail(s));
        verifyNoInteractions(mailSender);
    }

    @Test
    void logsSinDatosPersonales() {
        Logger logger = (Logger) LoggerFactory.getLogger(NotificacionEmailService.class);
        ListAppender<ILoggingEvent> capturador = new ListAppender<>();
        capturador.start();
        logger.addAppender(capturador);
        try {
            servicio.procesarNotificacionEmail(sobre("e1", "ACEPTADO", "RTX-1", "ana.perez@correo.cl", "luis.soto@correo.cl"));
            servicio.procesarNotificacionEmail(sobre("e1", "ACEPTADO", "RTX-1", "ana.perez@correo.cl", "luis.soto@correo.cl"));
        } finally {
            logger.detachAppender(capturador);
        }
        assertFalse(capturador.list.isEmpty());
        for (ILoggingEvent e : capturador.list) {
            String texto = e.getFormattedMessage();
            assertFalse(texto.contains("ana.perez@") || texto.contains("luis.soto@") || texto.contains("11111111-1") || texto.contains("22222222-2"), texto);
        }
    }
}
