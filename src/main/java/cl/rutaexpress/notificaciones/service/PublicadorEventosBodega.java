package cl.rutaexpress.notificaciones.service;

import cl.rutaexpress.notificaciones.config.PropiedadesMensajeria;
import cl.rutaexpress.notificaciones.config.RabbitMQConfig;
import cl.rutaexpress.notificaciones.dto.MensajeEnvelope;
import cl.rutaexpress.notificaciones.dto.TicketPickingGeneradoPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
public class PublicadorEventosBodega {

    private static final Logger log = LoggerFactory.getLogger(PublicadorEventosBodega.class);

    private final RabbitTemplate rabbitTemplate;
    private final int tiempoConfirmacionMs;

    public PublicadorEventosBodega(RabbitTemplate rabbitTemplate, PropiedadesMensajeria propiedadesMensajeria) {
        this.rabbitTemplate = rabbitTemplate;
        this.tiempoConfirmacionMs = (propiedadesMensajeria != null && propiedadesMensajeria.reintentos() != null)
                ? propiedadesMensajeria.reintentos().tiempoConfirmacionMs() : 5000;
    }

    public void publicarGenerado(MensajeEnvelope<TicketPickingGeneradoPayload> envelope) {
        CorrelationData correlationData = new CorrelationData(UUID.randomUUID().toString());

        rabbitTemplate.convertAndSend(
                RabbitMQConfig.EXCHANGE_DIRECT,
                RabbitMQConfig.ROUTING_KEY_TICKET_GENERADO,
                envelope,
                correlationData
        );

        try {
            CorrelationData.Confirm confirm = correlationData.getFuture().get(tiempoConfirmacionMs, TimeUnit.MILLISECONDS);
            if (confirm == null || !confirm.isAck()) {
                String razon = confirm != null ? confirm.getReason() : "NACK del broker";
                log.error("Broker rechazo publicacion de evento ticket generado: {}", razon);
                throw new AmqpException("Evento de ticket generado no confirmado: " + razon);
            }
            if (correlationData.getReturned() != null) {
                log.error("Mensaje devuelto por el broker al publicar evento ticket generado: unroutable");
                throw new AmqpException("Evento de ticket generado no confirmado (retornado)");
            }
            log.info("Evento ticket generado publicado y confirmado con ACK: ticketId={}",
                    envelope.datos() != null ? envelope.datos().ticketId() : null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("Publicacion interrumpida al esperar confirmacion para ticket {}",
                    envelope.datos() != null ? envelope.datos().ticketId() : null, e);
            throw new AmqpException("Evento de ticket generado interrumpido", e);
        } catch (ExecutionException | TimeoutException e) {
            log.error("Fallo la confirmacion de publicacion de ticket generado dentro del tiempo limite de {} ms", tiempoConfirmacionMs, e);
            throw new AmqpException("Evento de ticket generado no confirmado", e);
        }
    }
}
