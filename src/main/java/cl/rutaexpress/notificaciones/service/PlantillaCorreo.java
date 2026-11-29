package cl.rutaexpress.notificaciones.service;

import cl.rutaexpress.notificaciones.config.PropiedadesCorreo;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;
import java.util.regex.Pattern;

@Component
public class PlantillaCorreo {

    public record Contenido(String asunto, String cuerpo) { }

    private static final Pattern CODIGO = Pattern.compile("[A-Za-z0-9-]{1,40}");
    private static final Map<String, String[]> TEXTOS = Map.of(
            "ACEPTADO", new String[] {"aceptado", "fue aceptado en la sucursal y está en preparación."},
            "EN_RUTA", new String[] {"en ruta", "salió a reparto y va en camino a la dirección de destino."},
            "ENTREGADO", new String[] {"entregado", "fue entregado en la dirección de destino."});
    private final String urlPublica;

    public PlantillaCorreo(PropiedadesCorreo propiedades) {
        this.urlPublica = propiedades.urlPublica();
    }

    public Contenido construir(String estado, String codigo) {
        if (codigo == null || !CODIGO.matcher(codigo).matches()) {
            throw new IllegalArgumentException("Codigo de seguimiento no valido para el correo");
        }
        String[] texto = estado == null ? null : TEXTOS.get(estado);
        if (texto == null) {
            throw new IllegalArgumentException("Estado sin plantilla de correo");
        }
        String enlace = UriComponentsBuilder.fromHttpUrl(urlPublica).pathSegment("rastreo", codigo).build().toUriString();
        String asunto = "RutaExpress: envío " + codigo + " " + texto[0];
        String cuerpo = "Hola:\n\nEl envío " + codigo + " " + texto[1] + "\n\n"
                + "Puedes revisar su estado en " + enlace + "\n\n"
                + "Este es un mensaje automático de RutaExpress. No respondas a este correo.\n";
        return new Contenido(asunto, cuerpo);
    }
}
