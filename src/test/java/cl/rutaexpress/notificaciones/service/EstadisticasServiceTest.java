package cl.rutaexpress.notificaciones.service;

import cl.rutaexpress.notificaciones.consumer.TipoMensaje;
import cl.rutaexpress.notificaciones.dto.EstadisticasResponse;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class EstadisticasServiceTest {

    @Test
    void reintentoNoCuentaComoDlq() {
        EstadisticasService service = new EstadisticasService();
        service.registrarReintentoProgramado(TipoMensaje.EMAIL);
        service.registrarReintentoProgramado(TipoMensaje.EMAIL);
        service.registrarFallido(TipoMensaje.BODEGA);

        EstadisticasResponse response = service.obtenerEstadisticas();

        assertEquals(2, response.reintentosProgramados().email());
        assertEquals(0, response.reintentosProgramados().bodega());
        assertEquals(1, response.ticketsBodegaFallidos());
        assertEquals(1, response.totalMensajesEnviadosADLQ());
    }

    @Test
    void noEntregadosSeCuentanPorColaYLoNoPrevistoEnDesconocida() {
        EstadisticasService s = new EstadisticasService();
        s.registrarNoEntregado("q.cmd.email.dlq");
        s.registrarNoEntregado("q.cmd.email.dlq");
        s.registrarNoEntregado("q.evt.ticket.generado.dlq");
        s.registrarNoEntregado("cola.inventada");
        EstadisticasResponse r = s.obtenerEstadisticas();
        assertEquals(2L, r.noEntregadosPorCola().get("q.cmd.email.dlq"));
        assertEquals(1L, r.noEntregadosPorCola().get("q.evt.ticket.generado.dlq"));
        assertEquals(1L, r.noEntregadosPorCola().get("desconocida"));
        assertFalse(r.noEntregadosPorCola().containsKey("cola.inventada"));
        assertEquals(5, r.noEntregadosPorCola().size());
        assertEquals(4L, r.totalNoEntregadosRegistrados());
    }
}
