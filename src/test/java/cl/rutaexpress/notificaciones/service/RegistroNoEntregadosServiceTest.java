package cl.rutaexpress.notificaciones.service;

import cl.rutaexpress.notificaciones.config.RabbitMQConfig;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class RegistroNoEntregadosServiceTest {

    public static final String CUERPO_CON_DATOS_PERSONALES = """
            {"tipo":"EMAIL","eventoId":"evt-139","correlationId":"RTX-2026-P2YFB3",
             "datos":{"destinatario":"cliente.prueba@correo.cl","rut":"12.345.678-9"}}""";

    private final RegistroNoEntregadosService servicio =
            new RegistroNoEntregadosService(RabbitMQConfig.construirObjectMapper());

    public static Message mensaje(String clave, String cuerpo, boolean conXDeath, String colaOrigen) {
        MessageProperties props = new MessageProperties();
        props.setReceivedRoutingKey(clave);
        props.setDeliveryTag(7L);
        if (conXDeath) {
            props.setHeader("x-death", List.of(Map.of(
                    "queue", colaOrigen, "reason", "rejected", "count", 1L,
                    "time", Date.from(Instant.parse("2026-12-12T15:00:00Z")),
                    "exchange", "cmd.direct", "routing-keys", List.of("email.send"))));
        }
        return new Message(cuerpo.getBytes(StandardCharsets.UTF_8), props);
    }

    @Test
    void describeCorreoRechazado() {
        RegistroNoEntregado r = servicio.describir(
                mensaje("email.dead", CUERPO_CON_DATOS_PERSONALES, true, "q.cmd.email"));
        assertEquals(new RegistroNoEntregado("q.cmd.email.dlq", "q.cmd.email", "rejected", 1L,
                "2026-12-12T15:00:00Z", "EMAIL", "evt-139", "RTX-2026-P2YFB3"), r);
    }

    @Test
    void ticketGeneradoMuertoSeAsociaASuDlq() {
        RegistroNoEntregado r = servicio.describir(
                mensaje("ticket.generado.dead", "{}", true, "q.evt.ticket.generado"));
        assertEquals("q.evt.ticket.generado.dlq", r.colaDlq());
        assertEquals("q.evt.ticket.generado", r.colaOrigen());
    }

    @Test
    void cuerpoNoJsonQuedaDesconocido() {
        RegistroNoEntregado r = servicio.describir(
                mensaje("label.dead", "esto no es json", true, "q.cmd.label"));
        assertEquals("q.cmd.label.dlq", r.colaDlq());
        assertEquals("desconocido", r.tipo());
        assertEquals("desconocido", r.eventoId());
        assertEquals("rejected", r.motivo());
    }

    @Test
    void identificadorFueraDeListaBlancaQuedaInvalido() {
        String cuerpo = "{\"eventoId\":\"evt-1\\ncolaDlq=falsa\",\"tipo\":\"cliente.prueba@correo.cl\"}";
        RegistroNoEntregado r = servicio.describir(mensaje("email.dead", cuerpo, true, "q.cmd.email"));
        assertEquals("invalido", r.eventoId());
        assertEquals("invalido", r.tipo());
    }

    @Test
    void sinXDeathQuedaDesconocido() {
        RegistroNoEntregado r = servicio.describir(mensaje("warehouse.dead", "{}", false, null));
        assertEquals("q.cmd.warehouse.dlq", r.colaDlq());
        assertEquals("desconocido", r.colaOrigen());
        assertEquals("desconocido", r.motivo());
        assertEquals("desconocido", r.hora());
    }

    @Test
    void claveNoPrevistaVaADesconocida() {
        RegistroNoEntregado r = servicio.describir(mensaje("email.send", "{}", true, "q.cmd.email"));
        assertEquals("desconocida", r.colaDlq());
    }

    @Test
    void correlationIdDesdePropiedades() {
        Message m = mensaje("email.dead", "{\"eventoId\":\"evt-2\"}", true, "q.cmd.email");
        m.getMessageProperties().setCorrelationId("RTX-2026-AAAAAA");
        assertEquals("RTX-2026-AAAAAA", servicio.describir(m).correlationId());
    }
}
