package cl.rutaexpress.notificaciones.service;

import cl.rutaexpress.notificaciones.config.PropiedadesCorreo;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class RegistroCorreosEnviados {

    private final Cache<String, Boolean> enviados;

    @Autowired
    public RegistroCorreosEnviados(PropiedadesCorreo propiedades) {
        this(propiedades.idempotencia().maximo(), propiedades.idempotencia().duracion(), Ticker.systemTicker());
    }

    RegistroCorreosEnviados(long maximo, Duration duracion, Ticker ticker) {
        this.enviados = Caffeine.newBuilder().maximumSize(maximo).expireAfterWrite(duracion).ticker(ticker).build();
    }

    public boolean yaEnviado(String eventoId, String direccion) {
        return enviados.getIfPresent(clave(eventoId, direccion)) != null;
    }

    public void marcarEnviado(String eventoId, String direccion) {
        enviados.put(clave(eventoId, direccion), Boolean.TRUE);
    }

    private static String clave(String eventoId, String direccion) {
        return eventoId + "|" + direccion;
    }
}
