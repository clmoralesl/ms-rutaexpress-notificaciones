package cl.rutaexpress.notificaciones.consumer;

import cl.rutaexpress.notificaciones.config.RabbitMQConfig;
import cl.rutaexpress.notificaciones.service.EstadisticasService;
import cl.rutaexpress.notificaciones.service.RegistroNoEntregado;
import cl.rutaexpress.notificaciones.service.RegistroNoEntregadosService;
import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** Lee la copia de cada mensaje muerto; la DLQ conserva el original para la consola. */
@Component
public class RegistroNoEntregadosConsumer {

    private static final Logger log = LoggerFactory.getLogger(RegistroNoEntregadosConsumer.class);
    private final RegistroNoEntregadosService servicio;
    private final EstadisticasService estadisticas;

    public RegistroNoEntregadosConsumer(RegistroNoEntregadosService servicio, EstadisticasService estadisticas) {
        this.servicio = servicio;
        this.estadisticas = estadisticas;
    }

    @RabbitListener(
            queues = RabbitMQConfig.QUEUE_REGISTRO_NO_ENTREGADOS,
            containerFactory = "registroNoEntregadosListenerContainerFactory")
    public void registrar(Message message, Channel channel) {
        long tag = message.getMessageProperties().getDeliveryTag();
        try {
            RegistroNoEntregado r = servicio.describir(message);
            estadisticas.registrarNoEntregado(r.colaDlq());
            log.warn("Mensaje no entregado leido desde DLQ: colaDlq={}, colaOrigen={}, motivo={}, conteo={}, hora={}, tipo={}, eventoId={}, correlationId={}",
                    r.colaDlq(), r.colaOrigen(), r.motivo(), r.conteo(), r.hora(), r.tipo(), r.eventoId(), r.correlationId());
        } catch (RuntimeException e) {
            log.error("No se pudo describir un mensaje no entregado: error={}", e.getClass().getSimpleName());
        } finally {
            try {
                channel.basicAck(tag, false);
            } catch (IOException | RuntimeException e) {
                log.error("Fallo el ACK del registro de no entregados: error={}", e.getClass().getSimpleName());
            }
        }
    }
}
