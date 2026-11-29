package cl.rutaexpress.notificaciones.service;

import cl.rutaexpress.notificaciones.config.PropiedadesMensajeria;
import cl.rutaexpress.notificaciones.config.RabbitMQConfig;
import cl.rutaexpress.notificaciones.dto.MensajeEnvelope;
import cl.rutaexpress.notificaciones.dto.TicketPickingGeneradoPayload;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PublicadorEventosBodegaTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    private PublicadorEventosBodega publicador;

    @BeforeEach
    void setUp() {
        PropiedadesMensajeria props = new PropiedadesMensajeria(
                new PropiedadesMensajeria.LimitesCola(86400000, 10000),
                new PropiedadesMensajeria.LimitesCola(604800000, 50000),
                new PropiedadesMensajeria.Reintentos(3, 10000, 500)
        );
        publicador = new PublicadorEventosBodega(rabbitTemplate, props);
    }

    private MensajeEnvelope<TicketPickingGeneradoPayload> crearEnvelope() {
        TicketPickingGeneradoPayload datos = new TicketPickingGeneradoPayload(1L, 100L, "RTX-123", "ZONA-METRO");
        return MensajeEnvelope.de(RabbitMQConfig.TIPO_TICKET_GENERADO, datos);
    }

    @Test
    @DisplayName("Publicacion con ACK del broker responde normal")
    void publicacionExitosaConAck() {
        doAnswer(inv -> {
            CorrelationData cd = inv.getArgument(3);
            cd.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(eq(RabbitMQConfig.EXCHANGE_DIRECT), eq(RabbitMQConfig.ROUTING_KEY_TICKET_GENERADO), any(Object.class), any(CorrelationData.class));

        assertDoesNotThrow(() -> publicador.publicarGenerado(crearEnvelope()));
    }

    @Test
    @DisplayName("Publicacion con NACK del broker lanza AmqpException")
    void publicacionConNackLanzaAmqpException() {
        doAnswer(inv -> {
            CorrelationData cd = inv.getArgument(3);
            cd.getFuture().complete(new CorrelationData.Confirm(false, "cola llena"));
            return null;
        }).when(rabbitTemplate).convertAndSend(eq(RabbitMQConfig.EXCHANGE_DIRECT), eq(RabbitMQConfig.ROUTING_KEY_TICKET_GENERADO), any(Object.class), any(CorrelationData.class));

        assertThrows(AmqpException.class, () -> publicador.publicarGenerado(crearEnvelope()));
    }

    @Test
    @DisplayName("Mensaje devuelto unroutable lanza AmqpException")
    void mensajeDevueltoLanzaAmqpException() {
        doAnswer(inv -> {
            CorrelationData cd = inv.getArgument(3);
            cd.getFuture().complete(new CorrelationData.Confirm(true, null));
            cd.setReturned(new ReturnedMessage(new Message(new byte[0]), 312, "NO_ROUTE", "cmd.direct", "ticket.generado"));
            return null;
        }).when(rabbitTemplate).convertAndSend(eq(RabbitMQConfig.EXCHANGE_DIRECT), eq(RabbitMQConfig.ROUTING_KEY_TICKET_GENERADO), any(Object.class), any(CorrelationData.class));

        assertThrows(AmqpException.class, () -> publicador.publicarGenerado(crearEnvelope()));
    }

    @Test
    @DisplayName("Tiempo de espera agotado al esperar confirmacion lanza AmqpException")
    void tiempoAgotadoLanzaAmqpException() {
        // No completamos el future del CorrelationData; se agotaran los 500 ms configurados
        assertThrows(AmqpException.class, () -> publicador.publicarGenerado(crearEnvelope()));
    }

    @Test
    @DisplayName("AJ4: correlationId del CorrelationData es un UUID unico y no coincide con el envelope")
    void correlationDataUsaUuidPropio() {
        MensajeEnvelope<TicketPickingGeneradoPayload> env = new MensajeEnvelope<>(
                RabbitMQConfig.TIPO_TICKET_GENERADO,
                "evento-1",
                java.time.LocalDateTime.now(),
                "trace-1",
                "correlacion-fija-123",
                new TicketPickingGeneradoPayload(1L, 100L, "RTX-123", "ZONA-METRO")
        );

        doAnswer(inv -> {
            CorrelationData cd = inv.getArgument(3);
            cd.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(eq(RabbitMQConfig.EXCHANGE_DIRECT), eq(RabbitMQConfig.ROUTING_KEY_TICKET_GENERADO), any(Object.class), any(CorrelationData.class));

        publicador.publicarGenerado(env);

        ArgumentCaptor<CorrelationData> captor = ArgumentCaptor.forClass(CorrelationData.class);
        verify(rabbitTemplate).convertAndSend(eq(RabbitMQConfig.EXCHANGE_DIRECT), eq(RabbitMQConfig.ROUTING_KEY_TICKET_GENERADO), any(Object.class), captor.capture());
        assertNotEquals("correlacion-fija-123", captor.getValue().getId(), "El id del CorrelationData debe ser un UUID propio e independiente");
        assertNotEquals("evento-1", captor.getValue().getId());
    }
}
