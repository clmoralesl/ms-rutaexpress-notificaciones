package cl.rutaexpress.notificaciones.service;

import cl.rutaexpress.notificaciones.config.PropiedadesCorreo;
import cl.rutaexpress.notificaciones.config.PropiedadesMensajeria;
import cl.rutaexpress.notificaciones.config.PropiedadesMensajeria.LimitesCola;
import cl.rutaexpress.notificaciones.config.PropiedadesMensajeria.Reintentos;
import cl.rutaexpress.notificaciones.consumer.PoliticaReintentos;
import cl.rutaexpress.notificaciones.dto.MensajeEnvelope;
import cl.rutaexpress.notificaciones.dto.NotificacionEmailPayload;
import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.net.ServerSocket;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class CorreoGreenMailTest {

    @RegisterExtension
    static GreenMailExtension smtp = new GreenMailExtension(ServerSetupTest.SMTP)
            .withConfiguration(GreenMailConfiguration.aConfig().withUser("rutaexpress", "clave-correcta"));

    private JavaMailSenderImpl mailSender;
    private PoliticaReintentos politica;
    private NotificacionEmailService servicio;

    @BeforeEach
    void setUp() {
        mailSender = new JavaMailSenderImpl();
        mailSender.setHost("localhost");
        mailSender.setPort(ServerSetupTest.SMTP.getPort());
        mailSender.setUsername("rutaexpress");
        mailSender.setPassword("clave-correcta");
        Properties props = mailSender.getJavaMailProperties();
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.connectiontimeout", 2000);
        props.put("mail.smtp.timeout", 2000);
        props.put("mail.smtp.writetimeout", 2000);

        RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
        politica = new PoliticaReintentos(rabbitTemplate, new PropiedadesMensajeria(
                new LimitesCola(1, 1), new LimitesCola(1, 1), new Reintentos(3, 10000, 200)));

        PropiedadesCorreo p = new PropiedadesCorreo("http://localhost:4200", "no-responder@rutaexpress.cl",
                new PropiedadesCorreo.Idempotencia(100, Duration.ofHours(24)));
        servicio = new NotificacionEmailService(mailSender, new PlantillaCorreo(p), new RegistroCorreosEnviados(p), p);
    }

    private static MensajeEnvelope<NotificacionEmailPayload> sobre(String eventoId, String estado, String codigo, String rem, String dest) {
        return new MensajeEnvelope<>("EMAIL", eventoId, LocalDateTime.now(), "t", codigo, new NotificacionEmailPayload(
                1L, codigo, "11111111-1", "22222222-2", estado, "a", "m", LocalDateTime.now(), rem, dest));
    }

    @Test
    void envioRealLlegaAlBuzon() throws Exception {
        smtp.purgeEmailFromAllMailboxes();
        servicio.procesarNotificacionEmail(sobre("e-real", "EN_RUTA", "RTX-2026-0001", "rem@correo.cl", "dest@correo.cl"));
        MimeMessage[] recibidos = smtp.getReceivedMessages();
        assertEquals(2, recibidos.length);
        assertEquals("RutaExpress: envío RTX-2026-0001 en ruta", recibidos[0].getSubject());
        String cuerpo = (String) recibidos[0].getContent();
        assertTrue(cuerpo.contains("http://localhost:4200/rastreo/RTX-2026-0001"));
    }

    @Test
    void duplicadoUnSoloCorreoPorDireccion() throws Exception {
        smtp.purgeEmailFromAllMailboxes();
        var s = sobre("e-dup", "ENTREGADO", "RTX-2026-0002", "ana@correo.cl", "luis@correo.cl");
        servicio.procesarNotificacionEmail(s);
        int despuesDePrimero = smtp.getReceivedMessages().length;
        assertEquals(2, despuesDePrimero);
        servicio.procesarNotificacionEmail(s);
        int despuesDeSegundo = smtp.getReceivedMessages().length;
        assertEquals(despuesDePrimero, despuesDeSegundo);
    }

    @Test
    void servidorCaidoEsTransitorio() throws Exception {
        int puertoLibre;
        try (ServerSocket socket = new ServerSocket(0)) {
            puertoLibre = socket.getLocalPort();
        }
        JavaMailSenderImpl caidoSender = new JavaMailSenderImpl();
        caidoSender.setHost("localhost");
        caidoSender.setPort(puertoLibre);
        Properties props = caidoSender.getJavaMailProperties();
        props.put("mail.smtp.connectiontimeout", 2000);
        props.put("mail.smtp.timeout", 2000);
        props.put("mail.smtp.writetimeout", 2000);

        SimpleMailMessage m = new SimpleMailMessage();
        m.setTo("dest@correo.cl");
        m.setText("prueba");

        MailSendException ex = assertThrows(MailSendException.class, () -> caidoSender.send(m));
        assertEquals(PoliticaReintentos.Clasificacion.TRANSITORIO, politica.clasificar(ex));
    }

    @Test
    void credencialesIncorrectasEsPermanente() {
        JavaMailSenderImpl badAuthSender = new JavaMailSenderImpl();
        badAuthSender.setHost("localhost");
        badAuthSender.setPort(ServerSetupTest.SMTP.getPort());
        badAuthSender.setUsername("rutaexpress");
        badAuthSender.setPassword("clave-incorrecta");
        Properties props = badAuthSender.getJavaMailProperties();
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.connectiontimeout", 2000);
        props.put("mail.smtp.timeout", 2000);
        props.put("mail.smtp.writetimeout", 2000);

        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom("no-responder@rutaexpress.cl");
        m.setTo("dest@correo.cl");
        m.setSubject("test");
        m.setText("prueba");

        MailAuthenticationException e = assertThrows(MailAuthenticationException.class, () -> badAuthSender.send(m));
        assertEquals(PoliticaReintentos.Clasificacion.PERMANENTE, politica.clasificar(e));
    }
}
