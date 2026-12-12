package cl.rutaexpress.notificaciones.service;

public record RegistroNoEntregado(String colaDlq, String colaOrigen, String motivo, long conteo,
                                  String hora, String tipo, String eventoId, String correlationId) {
}
