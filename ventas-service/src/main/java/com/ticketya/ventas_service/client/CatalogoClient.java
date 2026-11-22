package com.ticketya.ventas_service.client;

import com.ticketya.ventas_service.config.TrazabilidadHttpFilter;
import com.ticketya.ventas_service.dto.EventoCatalogoDTO;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

import java.time.Duration;

@Component
public class CatalogoClient {

    private final RestClient restClient;

    public CatalogoClient(
            @Value("${ticketya.catalogo.url}") String catalogoUrl,
            @Value("${ticketya.catalogo.timeout-ms:3000}") long timeoutMs
    ) {
        // Timeout: si catálogo se cuelga, el pedido del cliente no queda esperando indefinidamente
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));
        this.restClient = RestClient.builder()
                .baseUrl(catalogoUrl)
                .requestFactory(factory)
                .requestInterceptor((request, body, execution) -> {
                    String correlationId = MDC.get(TrazabilidadHttpFilter.CORRELATION_ID_MDC_KEY);
                    if (correlationId != null && !correlationId.isBlank()) {
                        request.getHeaders().set(TrazabilidadHttpFilter.CORRELATION_ID_HEADER, correlationId);
                    }

                    ServletRequestAttributes attributes =
                            (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
                    if (attributes != null) {
                        String authorization =
                                attributes.getRequest().getHeader("Authorization");
                        if (authorization != null && !authorization.isBlank()) {
                            request.getHeaders().set("Authorization", authorization);
                        }

                        if (correlationId == null || correlationId.isBlank()) {
                            String requestCorrelationId =
                                    attributes.getRequest().getHeader(
                                            TrazabilidadHttpFilter.CORRELATION_ID_HEADER);
                            if (requestCorrelationId != null
                                    && !requestCorrelationId.isBlank()) {
                                request.getHeaders().set(
                                        TrazabilidadHttpFilter.CORRELATION_ID_HEADER,
                                        requestCorrelationId);
                            }
                        }
                    }
                    return execution.execute(request, body);
                })
                .build();
    }

    public EventoCatalogoDTO obtenerEvento(Long eventoId) {
        EventoCatalogoDTO evento;
        try {
            evento = restClient.get()
                    .uri("/api/eventos/{id}", eventoId)
                    .retrieve()
                    .body(EventoCatalogoDTO.class);
        } catch (HttpClientErrorException.NotFound e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Evento no encontrado con ID: " + eventoId);
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "El catálogo de eventos no está disponible en este momento. Probá de nuevo en unos segundos.");
        }

        if (evento == null || evento.getFechaHora() == null) {
            throw new IllegalStateException(
                    "Catálogo no devolvió la fecha del evento " + eventoId);
        }

        return evento;
    }
}