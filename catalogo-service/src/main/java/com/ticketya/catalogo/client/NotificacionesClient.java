package com.ticketya.catalogo.client;

import com.ticketya.catalogo.event.EventoModificadoEvent;
import com.ticketya.catalogo.event.EventoPublicadoEvent;
import com.ticketya.catalogo.resiliencia.LlamadaResiliente;
import com.ticketya.catalogo.resiliencia.ServicioExternoNoDisponibleException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Llamadas a notificaciones-service con timeout, reintentos con backoff y circuit breaker.
 * Los endpoints de notificaciones son idempotentes, así que reintentar no duplica avisos.
 */
@Component
public class NotificacionesClient {

    private final RestClient restClient;
    private final LlamadaResiliente llamada;

    public NotificacionesClient(
            @Value("${ticketya.notificaciones.url:http://localhost:8084}") String url,
            @Value("${ticketya.notificaciones.timeout-ms:3000}") long timeoutMs,
            @Value("${ticketya.notificaciones.intentos:3}") int intentos,
            @Value("${ticketya.notificaciones.espera-reintento-ms:500}") long esperaMs,
            @Value("${ticketya.notificaciones.circuito-abierto-ms:30000}") long abiertoMs,
            @Value("${ticketya.internal.secret}") String internalSecret) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));
        this.restClient = RestClient.builder()
                .baseUrl(url)
                .requestFactory(factory)
                .defaultHeader("X-Internal-Token", internalSecret)
                .build();
        this.llamada = new LlamadaResiliente("notificaciones",
                new LlamadaResiliente.Configuracion(timeoutMs, intentos, esperaMs, 10, 5, 50f, abiertoMs));
    }

    public void eventoPublicado(EventoPublicadoEvent e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("eventoId", e.eventoId());
        body.put("nombre", e.nombre());
        body.put("ciudad", e.ciudad());
        body.put("fechaHora", e.fechaHora());
        body.put("participantes", e.participantes());
        enviar("/internal/eventos-publicados", body, e.correlationId());
    }

    public void eventoModificado(EventoModificadoEvent e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("eventoId", e.eventoId());
        body.put("nombre", e.nombre());
        body.put("detalle", e.detalle());
        body.put("claveIdempotencia", e.claveIdempotencia());
        enviar("/internal/eventos-modificados", body, e.correlationId());
    }

    private void enviar(String ruta, Map<String, Object> body, String correlationId) {
        llamada.ejecutar(() -> {
            try {
                restClient.post()
                        .uri(ruta)
                        .headers(h -> {
                            if (correlationId != null) {
                                h.set("X-Correlation-Id", correlationId);
                            }
                        })
                        .body(body)
                        .retrieve()
                        .toBodilessEntity();
                return null;
            } catch (ResourceAccessException | HttpServerErrorException ex) {
                // caído, timeout o 5xx (por ejemplo, notificaciones no pudo consultar a preferencias): se reintenta
                throw new ServicioExternoNoDisponibleException("notificaciones-service: " + ex.getMessage(), ex);
            }
        });
    }
}
