package cl.rutaexpress.notificaciones.config;

import cl.rutaexpress.notificaciones.consumer.RegistroNoEntregadosConsumer;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;

class RegistroNoEntregadosFabricaTest {

    @Test
    void listenerUsaLaFabricaDedicada() throws Exception {
        RabbitListener anotacion = RegistroNoEntregadosConsumer.class
                .getMethod("registrar", Message.class, Channel.class).getAnnotation(RabbitListener.class);
        assertEquals("registroNoEntregadosListenerContainerFactory", anotacion.containerFactory());
    }

    @Test
    void fabricaDedicadaNoUsaElConvertidorJson() {
        SimpleRabbitListenerContainerFactory fabrica = new RabbitMQConfig()
                .registroNoEntregadosListenerContainerFactory(mock(ConnectionFactory.class));
        Object convertidor = ReflectionTestUtils.getField(fabrica, "messageConverter");
        assertFalse(convertidor instanceof org.springframework.amqp.support.converter.Jackson2JsonMessageConverter);
        assertFalse(convertidor instanceof org.springframework.amqp.support.converter.SimpleMessageConverter);
    }

    @Test
    void convertidorToleraCuerposYCabecerasHostiles() {
        MessageConverter convertidor = RabbitMQConfig.convertidorSinConversion();
        byte[] noJson = "no es json".getBytes(StandardCharsets.UTF_8);
        assertArrayEquals(noJson, (byte[]) convertidor.fromMessage(mensaje(noJson, "application/json", null)));
        byte[] basura = {(byte) 0xAC, (byte) 0xED, 0x00, 0x05, 0x01};
        assertArrayEquals(basura, (byte[]) convertidor.fromMessage(
                mensaje(basura, MessageProperties.CONTENT_TYPE_SERIALIZED_OBJECT, null)));
        assertArrayEquals(noJson, (byte[]) convertidor.fromMessage(
                mensaje(noJson, MessageProperties.CONTENT_TYPE_TEXT_PLAIN, "charset-inexistente")));
    }

    private static Message mensaje(byte[] cuerpo, String tipo, String codificacion) {
        MessageProperties props = new MessageProperties();
        props.setContentType(tipo);
        props.setContentEncoding(codificacion);
        return new Message(cuerpo, props);
    }
}
