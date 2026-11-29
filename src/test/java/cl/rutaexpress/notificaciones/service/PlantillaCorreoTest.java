package cl.rutaexpress.notificaciones.service;

import cl.rutaexpress.notificaciones.config.PropiedadesCorreo;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlantillaCorreoTest {

    private PlantillaCorreo plantilla(String url) {
        return new PlantillaCorreo(new PropiedadesCorreo(url, "no-responder@rutaexpress.cl",
                new PropiedadesCorreo.Idempotencia(100, Duration.ofHours(24))));
    }

    @Test
    void enlaceYAsunto() {
        var c = plantilla("http://localhost:4200").construir("EN_RUTA", "RTX-2026-0002");
        assertEquals("RutaExpress: envío RTX-2026-0002 en ruta", c.asunto());
        assertTrue(c.cuerpo().contains("http://localhost:4200/rastreo/RTX-2026-0002"));
    }

    @Test
    void urlConBarraFinal() {
        assertTrue(plantilla("http://localhost:4200/").construir("ENTREGADO", "RTX-1").cuerpo().contains("http://localhost:4200/rastreo/RTX-1"));
    }
}
