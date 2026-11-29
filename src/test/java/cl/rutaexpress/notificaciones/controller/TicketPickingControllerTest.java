package cl.rutaexpress.notificaciones.controller;

import cl.rutaexpress.notificaciones.service.TicketBodegaService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TicketPickingController.class)
class TicketPickingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TicketBodegaService ticketBodegaService;

    @Test
    @DisplayName("200 con application/pdf y cabecera Content-Disposition para ticket existente")
    void ticketExistenteResponde200Pdf() throws Exception {
        byte[] pdfFalso = "%PDF-1.4 falso".getBytes();
        when(ticketBodegaService.obtenerPdf("RTX-2026-TEST")).thenReturn(Optional.of(pdfFalso));

        mockMvc.perform(get("/api/notificaciones/tickets-picking/RTX-2026-TEST/pdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", containsString("inline; filename=\"ticket-picking-RTX-2026-TEST.pdf\"")))
                .andExpect(content().bytes(pdfFalso));
    }

    @Test
    @DisplayName("B17: 404 para codigo ausente en cache, sin generar nada")
    void codigoAusenteResponde404() throws Exception {
        when(ticketBodegaService.obtenerPdf("RTX-INEXISTENTE")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/notificaciones/tickets-picking/RTX-INEXISTENTE/pdf"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("B17: 400 para codigo con caracteres invalidos (ej. RE%2F..) o mas de 50 caracteres")
    void codigoInvalidoResponde400() throws Exception {
        mockMvc.perform(get("/api/notificaciones/tickets-picking/RE%2F../pdf"))
                .andExpect(status().isBadRequest());

        String cincuentaYUnChars = "A".repeat(51);
        mockMvc.perform(get("/api/notificaciones/tickets-picking/{codigo}/pdf", cincuentaYUnChars))
                .andExpect(status().isBadRequest());
    }
}
