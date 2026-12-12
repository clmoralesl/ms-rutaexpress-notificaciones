package cl.rutaexpress.notificaciones.controller;

import cl.rutaexpress.notificaciones.dto.EtiquetaPayload;
import cl.rutaexpress.notificaciones.dto.MensajeEnvelope;
import cl.rutaexpress.notificaciones.service.EtiquetaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EtiquetaController.class)
class EtiquetaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @SpyBean
    private EtiquetaService etiquetaService;

    private static EtiquetaPayload payload(String codigo) {
        return new EtiquetaPayload(1L, codigo, "18.123.456-7", "19.987.654-3",
                "Origen 100", "Destino 200", new BigDecimal("1.00"), "PDF_TERMICO_10X15", LocalDateTime.now());
    }

    @Test
    @DisplayName("GET pdf de una etiqueta generada retorna un PDF valido")
    void pdfDeEtiquetaGeneradaRetornaPdfValido() throws Exception {
        String codigo = "RTX-2026-T134GEN";
        etiquetaService.generarEtiqueta(MensajeEnvelope.de("ETIQUETA_ROTULADO_GENERAR", codigo, payload(codigo)));

        byte[] pdf = mockMvc.perform(get("/api/notificaciones/etiquetas/{c}/pdf", codigo))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", containsString("etiqueta-" + codigo + ".pdf")))
                .andReturn().getResponse().getContentAsByteArray();
        assertTrue(new String(pdf, 0, 5).startsWith("%PDF-"));

        mockMvc.perform(get("/api/notificaciones/etiquetas/{c}/estado", codigo))
                .andExpect(jsonPath("$.disponible", is(true)));
    }

    @Test
    @DisplayName("GET pdf de un codigo sin etiqueta retorna 404 y no genera un PDF de ejemplo")
    void pdfDeCodigoInexistenteRetorna404SinGenerarPdf() throws Exception {
        mockMvc.perform(get("/api/notificaciones/etiquetas/{c}/pdf", "RTX-2026-T134NOEX"))
                .andExpect(status().isNotFound());
        verify(etiquetaService, never()).generarPdf(any());
    }

    @Test
    @DisplayName("Tras consultar un codigo inexistente, estado sigue informando disponible=false")
    void estadoTrasConsultaInexistenteSigueNoDisponible() throws Exception {
        String codigo = "RTX-2026-T134EST";
        mockMvc.perform(get("/api/notificaciones/etiquetas/{c}/pdf", codigo))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/notificaciones/etiquetas/{c}/estado", codigo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disponible", is(false)));
    }

    @Test
    @DisplayName("Codigo fuera del patron en pdf y estado retorna 400 sin consultar el servicio")
    void codigoInvalidoEnRutaRetorna400() throws Exception {
        for (String codigo : new String[] {"RTX_2026", "A".repeat(51)}) {
            mockMvc.perform(get("/api/notificaciones/etiquetas/{c}/pdf", codigo))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get("/api/notificaciones/etiquetas/{c}/estado", codigo))
                    .andExpect(status().isBadRequest());
        }
        verify(etiquetaService, never()).obtenerPdfPorCodigo(any());
        verify(etiquetaService, never()).existeEtiqueta(any());
    }

    @Test
    @DisplayName("POST generar con codigo con salto de linea o nulo retorna 400 sin generar")
    void generarConCodigoInvalidoRetorna400() throws Exception {
        for (String codigo : new String[] {"RTX-1\r\nX-Inyectada: 1", null}) {
            mockMvc.perform(post("/api/notificaciones/etiquetas/generar")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(payload(codigo))))
                    .andExpect(status().isBadRequest());
        }
        verify(etiquetaService, never()).generarEtiqueta(any());
    }

    @Test
    @DisplayName("POST /api/notificaciones/etiquetas/generar genera y retorna PDF con metadatos personalizados")
    void testGenerarEtiquetaManual() throws Exception {
        EtiquetaPayload payload = new EtiquetaPayload(
                101L,
                "RT-MANUAL-999",
                "18.123.456-7",
                "19.987.654-3",
                "Av. Libertador Bernardo O'Higgins 1000",
                "Calle Los Conquistadores 2000, Providencia",
                new BigDecimal("5.50"),
                "PDF_TERMICO_10X15",
                LocalDateTime.now()
        );

        byte[] respuestaPdf = mockMvc.perform(post("/api/notificaciones/etiquetas/generar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payload)))
                .andExpect(status().isCreated())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", containsString("inline; filename=\"etiqueta-RT-MANUAL-999.pdf\"")))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();

        assertTrue(respuestaPdf.length > 500, "El tamano del PDF generado debe ser mayor a 500 bytes");
        String cabecera = new String(respuestaPdf, 0, 5);
        assertTrue(cabecera.startsWith("%PDF-"));
    }

    @Test
    @DisplayName("GET /api/notificaciones/etiquetas/{codigo}/estado retorna metadatos en JSON")
    void testConsultarEstadoEtiqueta() throws Exception {
        mockMvc.perform(get("/api/notificaciones/etiquetas/{codigo}/estado", "RT-ESTADO-123"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.codigoSeguimiento", is("RT-ESTADO-123")))
                .andExpect(jsonPath("$.formato", is("PDF_TERMICO_10X15")))
                .andExpect(jsonPath("$.urlDescarga", is("/api/notificaciones/etiquetas/RT-ESTADO-123/pdf")));
    }
}
