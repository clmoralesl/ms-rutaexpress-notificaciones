package cl.rutaexpress.notificaciones.service;

import cl.rutaexpress.notificaciones.dto.EtiquetaPayload;
import cl.rutaexpress.notificaciones.dto.MensajeEnvelope;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EtiquetaServiceTest {

    private final EtiquetaService servicio = new EtiquetaService();

    private static MensajeEnvelope<EtiquetaPayload> evento(String codigo) {
        EtiquetaPayload p = new EtiquetaPayload(1L, codigo, "18.123.456-7", "19.987.654-3",
                "Origen 100", "Destino 200", new BigDecimal("1.00"), "PDF_TERMICO_10X15", LocalDateTime.now());
        return MensajeEnvelope.de("ETIQUETA_ROTULADO_GENERAR", codigo, p);
    }

    @Test
    @DisplayName("Un codigo desconocido no genera PDF ni queda registrado en la cache")
    void codigoDesconocidoNoGeneraNiCachea() {
        assertTrue(servicio.obtenerPdfPorCodigo("RTX-2026-DESCON").isEmpty());
        assertFalse(servicio.existeEtiqueta("RTX-2026-DESCON"));
    }

    @Test
    @DisplayName("Una etiqueta generada se recupera con los mismos bytes")
    void etiquetaGeneradaSeRecupera() {
        byte[] generado = servicio.generarEtiqueta(evento("RTX-2026-GENOK1"));
        assertArrayEquals(generado, servicio.obtenerPdfPorCodigo("RTX-2026-GENOK1").orElseThrow());
        assertTrue(servicio.existeEtiqueta("RTX-2026-GENOK1"));
    }

    @Test
    @DisplayName("Un evento con codigo fuera del patron se rechaza y no queda en la cache")
    void generarConCodigoInvalidoLanzaExcepcion() {
        assertThrows(IllegalArgumentException.class, () -> servicio.generarEtiqueta(evento("RTX/../2026")));
        assertFalse(servicio.existeEtiqueta("RTX/../2026"));
    }
}
