package cl.rutaexpress.notificaciones.controller;

import cl.rutaexpress.notificaciones.service.TicketBodegaService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/notificaciones/tickets-picking")
public class TicketPickingController {

    private static final Pattern PATRON_CODIGO = Pattern.compile("^[A-Za-z0-9-]{1,50}$");

    private final TicketBodegaService ticketBodegaService;

    public TicketPickingController(TicketBodegaService ticketBodegaService) {
        this.ticketBodegaService = ticketBodegaService;
    }

    @GetMapping("/{codigoSeguimiento}/pdf")
    public ResponseEntity<byte[]> obtenerPdfTicket(@PathVariable String codigoSeguimiento) {
        if (codigoSeguimiento == null || !PATRON_CODIGO.matcher(codigoSeguimiento).matches()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }

        Optional<byte[]> pdfOpt = ticketBodegaService.obtenerPdf(codigoSeguimiento);
        if (pdfOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.set(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"ticket-picking-" + codigoSeguimiento + ".pdf\"");

        return new ResponseEntity<>(pdfOpt.get(), headers, HttpStatus.OK);
    }
}
