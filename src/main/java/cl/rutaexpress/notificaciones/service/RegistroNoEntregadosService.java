package cl.rutaexpress.notificaciones.service;

import cl.rutaexpress.notificaciones.config.RabbitMQConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Extrae de un mensaje muerto solo metadatos seguros de registrar; nunca el cuerpo. */
@Service
public class RegistroNoEntregadosService {

    static final String DESCONOCIDO = "desconocido";
    static final String INVALIDO = "invalido";
    private static final Pattern IDENTIFICADOR = Pattern.compile("[A-Za-z0-9._:\\-]{1,64}");

    private final ObjectMapper objectMapper;

    public RegistroNoEntregadosService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public RegistroNoEntregado describir(Message message) {
        MessageProperties props = message.getMessageProperties();
        String colaDlq = RabbitMQConfig.DLQ_POR_CLAVE_MUERTA
                .getOrDefault(props.getReceivedRoutingKey(), RabbitMQConfig.COLA_DESCONOCIDA);
        Map<?, ?> muerte = ultimaMuerte(props.getHeaders().get("x-death"));
        JsonNode cuerpo = leerCuerpo(message.getBody());
        String correlationId = texto(cuerpo, "correlationId");
        if (correlationId == null) {
            correlationId = props.getCorrelationId();
        }
        return new RegistroNoEntregado(
                colaDlq,
                sanear(muerte.get("queue")),
                sanear(muerte.get("reason")),
                muerte.get("count") instanceof Number n ? n.longValue() : 0L,
                muerte.get("time") instanceof Date d ? d.toInstant().toString() : DESCONOCIDO,
                sanear(texto(cuerpo, "tipo")),
                sanear(texto(cuerpo, "eventoId")),
                sanear(correlationId));
    }

    private static Map<?, ?> ultimaMuerte(Object cabecera) {
        // x-death viene ordenada de la muerte mas reciente a la mas antigua
        if (cabecera instanceof List<?> lista && !lista.isEmpty() && lista.get(0) instanceof Map<?, ?> m) {
            return m;
        }
        return Map.of();
    }

    private JsonNode leerCuerpo(byte[] cuerpo) {
        if (cuerpo == null || cuerpo.length == 0) {
            return null;
        }
        try {
            JsonNode nodo = objectMapper.readTree(cuerpo);
            return nodo != null && nodo.isObject() ? nodo : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        if (cuerpo == null) {
            return null;
        }
        JsonNode valor = cuerpo.get(campo);
        return valor != null && valor.isTextual() ? valor.asText() : null;
    }

    static String sanear(Object valor) {
        if (valor == null) {
            return DESCONOCIDO;
        }
        String texto = valor.toString();
        return IDENTIFICADOR.matcher(texto).matches() ? texto : INVALIDO;
    }
}
