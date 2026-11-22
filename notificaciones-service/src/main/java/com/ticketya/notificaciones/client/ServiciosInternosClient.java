package com.ticketya.notificaciones.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;

/**
 * Consultas internas a preferencias-service (quién sigue a un artista) y ventas-service (quién tiene entradas).
 * Si el otro servicio falla, se lanza ServicioNoDisponibleException: el endpoint responde 503 y quien lo llamó
 * (catálogo) reintenta. No se devuelve una lista vacía, porque eso se confundiría con "no hay nadie a quien avisar".
 */
@Slf4j
@Component
public class ServiciosInternosClient {

    private static final ParameterizedTypeReference<List<String>> LISTA = new ParameterizedTypeReference<>() {};

    private final RestClient preferencias;
    private final RestClient ventas;

    public ServiciosInternosClient(@Value("${ticketya.preferencias.url}") String preferenciasUrl,
                                   @Value("${ticketya.ventas.url}") String ventasUrl,
                                   @Value("${ticketya.servicios.timeout-ms:2000}") long timeoutMs,
                                   @Value("${ticketya.internal.secret}") String internalSecret) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));
        this.preferencias = RestClient.builder().baseUrl(preferenciasUrl).requestFactory(factory)
                .defaultHeader("X-Internal-Token", internalSecret).build();
        this.ventas = RestClient.builder().baseUrl(ventasUrl).requestFactory(factory)
                .defaultHeader("X-Internal-Token", internalSecret).build();
    }

    public List<String> clientesInteresadosEnArtista(String artista, String ciudad) {
        try {
            List<String> ids = preferencias.get()
                    .uri(u -> u.path("/internal/preferencias/interesados")
                            .queryParam("artista", artista)
                            .queryParamIfPresent("ciudad", java.util.Optional.ofNullable(ciudad))
                            .build())
                    .retrieve()
                    .body(LISTA);
            return ids != null ? ids : List.of();
        } catch (RestClientException e) {
            throw new ServicioNoDisponibleException("preferencias-service no respondió: " + e.getMessage());
        }
    }

    public List<String> compradoresDelEvento(Long eventoId) {
        try {
            List<String> ids = ventas.get()
                    .uri("/internal/eventos/{id}/compradores", eventoId)
                    .retrieve()
                    .body(LISTA);
            return ids != null ? ids : List.of();
        } catch (RestClientException e) {
            throw new ServicioNoDisponibleException("ventas-service no respondió: " + e.getMessage());
        }
    }

    public static class ServicioNoDisponibleException extends RuntimeException {
        public ServicioNoDisponibleException(String mensaje) {
            super(mensaje);
        }
    }
}
