package cl.rutaexpress.notificaciones.consumer;

import cl.rutaexpress.notificaciones.config.RabbitMQConfig;
import cl.rutaexpress.notificaciones.service.EstadisticasService;
import cl.rutaexpress.notificaciones.service.RegistroNoEntregadosService;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static cl.rutaexpress.notificaciones.service.RegistroNoEntregadosServiceTest.CUERPO_CON_DATOS_PERSONALES;
import static cl.rutaexpress.notificaciones.service.RegistroNoEntregadosServiceTest.mensaje;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

@ExtendWith(OutputCaptureExtension.class)
class RegistroNoEntregadosConsumerTest {

    private final EstadisticasService estadisticas = new EstadisticasService();
    private final RegistroNoEntregadosService servicio =
            spy(new RegistroNoEntregadosService(RabbitMQConfig.construirObjectMapper()));
    private final RegistroNoEntregadosConsumer consumidor = new RegistroNoEntregadosConsumer(servicio, estadisticas);
    private final Channel canal = mock(Channel.class);

    @Test
    void registroNoContieneDatosPersonales(CapturedOutput salida) throws Exception {
        consumidor.registrar(mensaje("email.dead", CUERPO_CON_DATOS_PERSONALES, true, "q.cmd.email"), canal);
        assertTrue(salida.getOut().contains("colaDlq=q.cmd.email.dlq"));
        assertTrue(salida.getOut().contains("motivo=rejected"));
        assertFalse(salida.getOut().contains("cliente.prueba@correo.cl"));
        assertFalse(salida.getOut().contains("12.345.678-9"));
        assertEquals(1L, estadisticas.obtenerEstadisticas().noEntregadosPorCola().get("q.cmd.email.dlq"));
        verify(canal).basicAck(7L, false);
    }

    @Test
    void cuerpoIlegibleSeConfirma() throws Exception {
        MessageProperties props = new MessageProperties();
        props.setReceivedRoutingKey("label.dead");
        props.setDeliveryTag(9L);
        consumidor.registrar(new Message(new byte[]{(byte) 0xFF, (byte) 0xFE, 0x00}, props), canal);
        verify(canal).basicAck(9L, false);
        assertEquals(1L, estadisticas.obtenerEstadisticas().noEntregadosPorCola().get("q.cmd.label.dlq"));
    }

    @Test
    void confirmaSiempreYNuncaRechaza() throws Exception {
        Message m = mensaje("email.dead", "{}", true, "q.cmd.email");
        doThrow(new IllegalStateException("falla")).when(servicio).describir(any());
        consumidor.registrar(m, canal);
        verify(canal).basicAck(7L, false);
        verify(canal, never()).basicNack(anyLong(), anyBoolean(), anyBoolean());
        verify(canal, never()).basicReject(anyLong(), anyBoolean());
    }
}
