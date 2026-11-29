package cl.rutaexpress.notificaciones.dto;

public record TicketPickingGeneradoPayload(
        Long ticketId,
        Long envioId,
        String codigoSeguimiento,
        String zonaPicking
) {
}
