package cl.rutaexpress.notificaciones.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EnmascaradorCorreoTest {

    @ParameterizedTest
    @CsvSource({"ana.perez@correo.cl,a***@correo.cl", "a@b.cl,a***@b.cl", "sinarroba,***", "@correo.cl,***", "ana@,***"})
    void enmascara(String entrada, String esperado) {
        assertEquals(esperado, EnmascaradorCorreo.enmascarar(entrada));
    }

    @Test
    void nuloOVacio() {
        assertEquals("(sin correo)", EnmascaradorCorreo.enmascarar(null));
        assertEquals("(sin correo)", EnmascaradorCorreo.enmascarar(" "));
    }
}
