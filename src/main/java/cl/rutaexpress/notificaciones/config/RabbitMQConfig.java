package cl.rutaexpress.notificaciones.config;

import cl.rutaexpress.notificaciones.dto.MensajeEnvelope;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.amqp.RabbitTemplateCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
public class RabbitMQConfig {

    private static final Logger log = LoggerFactory.getLogger(RabbitMQConfig.class);

    public static final String QUEUE_EMAIL = "q.cmd.email";
    public static final String QUEUE_EMAIL_DLQ = "q.cmd.email.dlq";
    public static final String QUEUE_EMAIL_RETRY = "q.cmd.email.retry";

    public static final String QUEUE_WAREHOUSE = "q.cmd.warehouse";
    public static final String QUEUE_WAREHOUSE_DLQ = "q.cmd.warehouse.dlq";
    public static final String QUEUE_WAREHOUSE_RETRY = "q.cmd.warehouse.retry";

    public static final String QUEUE_LABEL = "q.cmd.label";
    public static final String QUEUE_LABEL_DLQ = "q.cmd.label.dlq";
    public static final String QUEUE_LABEL_RETRY = "q.cmd.label.retry";

    public static final String EXCHANGE_DIRECT = "cmd.direct";
    public static final String EXCHANGE_TOPIC = "cmd.topic";
    public static final String EXCHANGE_DEAD_LETTER = "cmd.dead.dlx";

    // Claves de enrutamiento directas (cmd.direct)
    public static final String ROUTING_KEY_EMAIL = "email.send";
    public static final String ROUTING_KEY_WAREHOUSE = "warehouse.ticket";
    public static final String ROUTING_KEY_LABEL = "label.gen";
    public static final String ROUTING_KEY_TICKET_GENERADO = "ticket.generado";
    public static final String TIPO_TICKET_GENERADO = "TICKET_PICKING_GENERADO";

    // Patrones de suscripcion (cmd.topic)
    public static final String PATRON_EMAIL = "email.*";
    public static final String PATRON_WAREHOUSE = "warehouse.#";
    public static final String PATRON_LABEL = "label.*";

    // Claves de dead letter (cmd.dead.dlx)
    public static final String DEAD_LETTER_KEY_EMAIL = "email.dead";
    public static final String DEAD_LETTER_KEY_WAREHOUSE = "warehouse.dead";
    public static final String DEAD_LETTER_KEY_LABEL = "label.dead";
    public static final String QUEUE_TICKET_GENERADO_DLQ = "q.evt.ticket.generado.dlq";
    public static final String DEAD_LETTER_KEY_TICKET_GENERADO = "ticket.generado.dead";
    public static final String QUEUE_REGISTRO_NO_ENTREGADOS = "q.cmd.dead.registro";
    public static final String COLA_DESCONOCIDA = "desconocida";

    // DLQ asociada a cada clave con que el broker deriva a cmd.dead.dlx (orden fijo para el endpoint)
    public static final Map<String, String> DLQ_POR_CLAVE_MUERTA = orden(
            DEAD_LETTER_KEY_EMAIL, QUEUE_EMAIL_DLQ,
            DEAD_LETTER_KEY_WAREHOUSE, QUEUE_WAREHOUSE_DLQ,
            DEAD_LETTER_KEY_LABEL, QUEUE_LABEL_DLQ,
            DEAD_LETTER_KEY_TICKET_GENERADO, QUEUE_TICKET_GENERADO_DLQ);

    private static Map<String, String> orden(String... pares) {
        Map<String, String> mapa = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            mapa.put(pares[i], pares[i + 1]);
        }
        return Collections.unmodifiableMap(mapa);
    }

    public static ObjectMapper construirObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        return mapper;
    }

    @Bean
    public RabbitTemplateCustomizer plantillaConDevoluciones() {
        return plantilla -> {
            plantilla.setMandatory(true);
            plantilla.setReturnsCallback(devuelto -> log.warn(
                    "Mensaje no enrutable devuelto por el broker: destino={}, codigo={}",
                    devuelto.getRoutingKey(), devuelto.getReplyCode()));
        };
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(construirObjectMapper());
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTrustedPackages("*");
        Map<String, Class<?>> idClassMapping = new HashMap<>();
        idClassMapping.put("cl.rutaexpress.envios.dto.MensajeEnvelope", MensajeEnvelope.class);
        idClassMapping.put("cl.rutaexpress.notificaciones.dto.MensajeEnvelope", MensajeEnvelope.class);
        typeMapper.setIdClassMapping(idClassMapping);
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            MessageConverter messageConverter) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(messageConverter);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setPrefetchCount(10);
        return factory;
    }

    /** Fabrica sin MessageConverter JSON para que q.cmd.dead.registro acepte cuerpos ilegibles o no JSON. */
    @Bean
    public SimpleRabbitListenerContainerFactory registroNoEntregadosListenerContainerFactory(
            ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(convertidorSinConversion());
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setPrefetchCount(10);
        return factory;
    }

    /** Entrega el cuerpo tal cual; nunca falla, sea cual sea content_type o content_encoding. */
    public static MessageConverter convertidorSinConversion() {
        return new MessageConverter() {
            @Override
            public Message toMessage(Object objeto, MessageProperties propiedades) {
                if (objeto instanceof byte[] bytes) {
                    return new Message(bytes, propiedades);
                }
                throw new MessageConversionException("Solo se admiten bytes");
            }

            @Override
            public Object fromMessage(Message mensaje) {
                return mensaje.getBody();
            }
        };
    }
}
