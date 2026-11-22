package com.ticketya.ventas_service.client;

import com.ticketya.ventas_service.config.TrazabilidadHttpFilter;
import com.ticketya.ventas_service.resiliencia.LlamadaResiliente;
import com.ticketya.ventas_service.resiliencia.ServicioExternoNoDisponibleException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Llamadas a notificaciones-service con timeout, reintentos y circuit breaker (LlamadaResiliente).
 * Reintentar es seguro: cada aviso lleva una clave de idempotencia y notificaciones no lo manda dos veces.
 *
 * Solo se reintentan las fallas transitorias (caído, timeout, 5xx). Un 4xx significa que el pedido está mal
 * y repetirlo no lo arregla.
 */
@Component
public class NotificacionesClient {

    private final RestClient restClient;
    private final LlamadaResiliente llamada;

    public NotificacionesClient(
            @Value("${ticketya.notificaciones.url:http://localhost:8084}") String url,
            @Value("${ticketya.notificaciones.timeout-ms:2000}") long timeoutMs,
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

    public void notificar(String tipo, List<String> destinatarios, String titulo, String mensaje, Long eventoId,
                          String claveIdempotencia, String correlationId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tipo", tipo);
        body.put("destinatarios", destinatarios);
        body.put("titulo", titulo);
        body.put("mensaje", mensaje);
        body.put("eventoId", eventoId);
        body.put("claveIdempotencia", claveIdempotencia);

        llamada.ejecutar(() -> {
            try {
                restClient.post()
                        .uri("/internal/notificaciones")
                        .headers(h -> {
                            if (correlationId != null) {
                                h.set(TrazabilidadHttpFilter.CORRELATION_ID_HEADER, correlationId);
                            }
                        })
                        .body(body)
                        .retrieve()
                        .toBodilessEntity();
                return null;
            } catch (ResourceAccessException | HttpServerErrorException e) {
                throw new ServicioExternoNoDisponibleException("notificaciones-service: " + e.getMessage(), e);
            }
        });
    }

    public CircuitBreaker.State estadoCircuito() {
        return llamada.estado();
    }
}
