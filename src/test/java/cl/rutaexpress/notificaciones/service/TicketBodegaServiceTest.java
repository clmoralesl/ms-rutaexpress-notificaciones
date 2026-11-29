package cl.rutaexpress.notificaciones.service;

import cl.rutaexpress.notificaciones.config.PropiedadesMensajeria;
import cl.rutaexpress.notificaciones.config.PropiedadesTicketsPicking;
import cl.rutaexpress.notificaciones.consumer.PoliticaReintentos;
import cl.rutaexpress.notificaciones.dto.MensajeEnvelope;
import cl.rutaexpress.notificaciones.dto.TicketBodegaPayload;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
@ExtendWith(OutputCaptureExtension.class)
class TicketBodegaServiceTest {

    @Mock
    private PublicadorEventosBodega publicadorEventosBodega;

    private TicketBodegaService service;

    @BeforeEach
    void setUp() {
        PropiedadesTicketsPicking props = new PropiedadesTicketsPicking(
                new PropiedadesTicketsPicking.Cache(5000, Duration.ofDays(7)));
        service = new TicketBodegaService(publicadorEventosBodega, props);
    }

    private MensajeEnvelope<TicketBodegaPayload> crearEnvelope(Long ticketId, String rutRemitente, String rutDestinatario, String codigo) {
        TicketBodegaPayload payload = new TicketBodegaPayload(
                100L,
                codigo,
                rutRemitente,
                rutDestinatario,
                "Av. Libertador 1234",
                "Calle Los Platanos 567",
                new BigDecimal("4.50"),
                LocalDateTime.now(),
                "Manipular con cuidado",
                "Av. Libertador",
                "1234",
                null,
                "Santiago",
                "Metropolitana de Santiago",
                "Calle Los Platanos",
                "567",
                null,
                "Concepcion",
                "Biobio",
                ticketId,
                "ZONA-SUR"
        );
        return MensajeEnvelope.de("TICKET_BODEGA_GENERAR", payload);
    }

    @Test
    @DisplayName("B18: PDF y log no contienen RUT ni calle")
    void pdfYLogSinRut(CapturedOutput output) throws Exception {
        String rutRem = "12.345.678-5";
        String rutDest = "98.765.432-1";
        MensajeEnvelope<TicketBodegaPayload> env = crearEnvelope(10L, rutRem, rutDest, "RTX-2026-BODEGA01");

        byte[] pdfBytes = service.generarTicketPicking(env);
        assertNotNull(pdfBytes);

        PdfReader reader = new PdfReader(pdfBytes);
        PdfTextExtractor extractor = new PdfTextExtractor(reader);
        String textoPdf = extractor.getTextFromPage(1);

        assertFalse(textoPdf.contains(rutRem), "PDF no debe contener RUT remitente con puntos");
        assertFalse(textoPdf.contains("12345678"), "PDF no debe contener RUT remitente limpio");
        assertFalse(textoPdf.contains(rutDest), "PDF no debe contener RUT destinatario");
        assertFalse(textoPdf.contains("Libertador"), "PDF no debe contener calle origen");
        assertFalse(textoPdf.contains("Platanos"), "PDF no debe contener calle destino");

        String logSalida = output.getOut();
        assertFalse(logSalida.contains(rutRem), "Log no debe contener RUT remitente");
        assertFalse(logSalida.contains("12345678"), "Log no debe contener RUT remitente limpio");
        assertFalse(logSalida.contains(rutDest), "Log no debe contener RUT destinatario");
        assertFalse(logSalida.contains("Libertador"), "Log no debe contener calle");
    }

    @Test
    @DisplayName("PDF generado tiene 80 mm de ancho (226.8 pt)")
    void pdfAnchoOchentaMm() throws Exception {
        MensajeEnvelope<TicketBodegaPayload> env = crearEnvelope(10L, "11.111.111-1", "22.222.222-2", "RTX-2026-BODEGA02");
        byte[] pdfBytes = service.generarTicketPicking(env);

        PdfReader reader = new PdfReader(pdfBytes);
        float width = reader.getPageSize(1).getWidth();
        assertEquals(226.8f, width, 0.5f, "El ancho del ticket termico de 80 mm debe ser ~226.8 pt");
    }

    @Test
    @DisplayName("B19: publicacion no confirmada es error TRANSITORIO")
    void eventoNoConfirmadoEsTransitorio() {
        MensajeEnvelope<TicketBodegaPayload> env = crearEnvelope(10L, "11.111.111-1", "22.222.222-2", "RTX-2026-BODEGA03");
        doThrow(new AmqpException("Evento de ticket generado no confirmado"))
                .when(publicadorEventosBodega).publicarGenerado(any());

        AmqpException ex = assertThrows(AmqpException.class, () -> service.generarTicketPicking(env));

        PoliticaReintentos politica = new PoliticaReintentos(
                null,
                new PropiedadesMensajeria(
                        new PropiedadesMensajeria.LimitesCola(86400000, 10000),
                        new PropiedadesMensajeria.LimitesCola(604800000, 50000),
                        new PropiedadesMensajeria.Reintentos(3, 10000, 5000)
                )
        );
        assertEquals(PoliticaReintentos.Clasificacion.TRANSITORIO, politica.clasificar(ex));
    }

    @Test
    @DisplayName("B20: mensaje antiguo sin ticketId genera PDF y no publica evento")
    void mensajeAntiguoSinTicketId() {
        MensajeEnvelope<TicketBodegaPayload> env = crearEnvelope(null, "11.111.111-1", "22.222.222-2", "RTX-2026-BODEGA04");
        byte[] pdfBytes = service.generarTicketPicking(env);

        assertNotNull(pdfBytes);
        assertTrue(service.obtenerPdf("RTX-2026-BODEGA04").isPresent());
        verify(publicadorEventosBodega, never()).publicarGenerado(any());
    }

    @Test
    @DisplayName("Codigo invalido lanza IllegalArgumentException (error permanente)")
    void codigoInvalidoEsPermanente() {
        MensajeEnvelope<TicketBodegaPayload> env = crearEnvelope(10L, "11.111.111-1", "22.222.222-2", "../x");
        assertThrows(IllegalArgumentException.class, () -> service.generarTicketPicking(env));
    }
}
