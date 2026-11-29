package cl.rutaexpress.notificaciones.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegistroCorreosEnviadosTest {

    private final AtomicLong nanos = new AtomicLong();
    private final RegistroCorreosEnviados registro = new RegistroCorreosEnviados(100, Duration.ofHours(24), nanos::get);

    @Test
    void marcaPorEventoYDireccion() {
        registro.marcarEnviado("e1", "ana@correo.cl");
        assertTrue(registro.yaEnviado("e1", "ana@correo.cl"));
        assertFalse(registro.yaEnviado("e1", "luis@correo.cl"));
        assertFalse(registro.yaEnviado("e2", "ana@correo.cl"));
    }

    @Test
    void expiraTras24Horas() {
        registro.marcarEnviado("e1", "ana@correo.cl");
        nanos.addAndGet(Duration.ofHours(24).plusSeconds(1).toNanos());
        assertFalse(registro.yaEnviado("e1", "ana@correo.cl"));
    }
}
