package cl.rutaexpress.notificaciones.dto;

import java.time.LocalDateTime;
import java.util.Map;

public record EstadisticasResponse(
        long emailsProcesados,
        long emailsFallidos,
        long ticketsBodegaProcesados,
        long ticketsBodegaFallidos,
        long etiquetasProcesadas,
        long etiquetasFallidas,
        long totalMensajesProcesados,
        long totalMensajesEnviadosADLQ,
        ReintentosProgramados reintentosProgramados,
        Map<String, Long> noEntregadosPorCola,
        long totalNoEntregadosRegistrados,
        LocalDateTime timestamp
) {
    public record ReintentosProgramados(long email, long bodega, long etiqueta) {
    }
}
