package cl.rutaexpress.notificaciones.consumer;

import cl.rutaexpress.notificaciones.config.PropiedadesCorreo;
import cl.rutaexpress.notificaciones.config.PropiedadesMensajeria;
import cl.rutaexpress.notificaciones.config.PropiedadesMensajeria.LimitesCola;
import cl.rutaexpress.notificaciones.config.PropiedadesMensajeria.Reintentos;
import cl.rutaexpress.notificaciones.config.RabbitMQConfig;
import cl.rutaexpress.notificaciones.dto.MensajeEnvelope;
import cl.rutaexpress.notificaciones.dto.NotificacionEmailPayload;
import cl.rutaexpress.notificaciones.service.EstadisticasService;
import cl.rutaexpress.notificaciones.service.NotificacionEmailService;
import cl.rutaexpress.notificaciones.service.PlantillaCorreo;
import cl.rutaexpress.notificaciones.service.RegistroCorreosEnviados;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConsumidorCorreoDuplicadoTest {

    @Mock private JavaMailSender mailSender;
    @Mock private MessageConverter messageConverter;
    @Mock private RabbitTemplate rabbitTemplate;
    @Mock private EstadisticasService estadisticas;
    @Mock private Channel channel;

    private EmailConsumer consumer;

    @BeforeEach
    void setUp() {
        PropiedadesCorreo p = new PropiedadesCorreo("http://localhost:4200", "no-responder@rutaexpress.cl",
                new PropiedadesCorreo.Idempotencia(100, Duration.ofHours(24)));
        NotificacionEmailService emailService = new NotificacionEmailService(
                mailSender, new PlantillaCorreo(p), new RegistroCorreosEnviados(p), p);
        PoliticaReintentos politica = new PoliticaReintentos(rabbitTemplate, new PropiedadesMensajeria(
                new LimitesCola(1, 1), new LimitesCola(1, 1), new Reintentos(3, 10000, 200)));
        ProcesadorMensajes procesador = new ProcesadorMensajes(
                messageConverter, RabbitMQConfig.construirObjectMapper(), politica, estadisticas);
        consumer = new EmailConsumer(emailService, procesador);
    }

    @Test
    void duplicadoConMismoEventoIdEnviaUnaSolaVezPorDireccionYAckAmbos() throws IOException {
        MensajeEnvelope<NotificacionEmailPayload> sobre = new MensajeEnvelope<>(
                "EMAIL", "evento-dup-123", LocalDateTime.now(), "trace-1", "RTX-1",
                new NotificacionEmailPayload(1L, "RTX-1", "11111111-1", "22222222-2",
                        "EN_RUTA", "asunto", "mensaje", LocalDateTime.now(),
                        "rem@correo.cl", "dest@correo.cl"));

        when(messageConverter.fromMessage(any(Message.class))).thenReturn(sobre);

        MessageProperties p1 = new MessageProperties();
        p1.setDeliveryTag(1L);
        Message m1 = new Message(new byte[0], p1);

        MessageProperties p2 = new MessageProperties();
        p2.setDeliveryTag(2L);
        Message m2 = new Message(new byte[0], p2);

        consumer.recibirNotificacionEmail(m1, channel);
        consumer.recibirNotificacionEmail(m2, channel);

        verify(channel).basicAck(1L, false);
        verify(channel).basicAck(2L, false);
        verify(mailSender, times(2)).send(any(SimpleMailMessage.class));
        verify(channel, never()).basicNack(anyLong(), anyBoolean(), anyBoolean());
    }
}
