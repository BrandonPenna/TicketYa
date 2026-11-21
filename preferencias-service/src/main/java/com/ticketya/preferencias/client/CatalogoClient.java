package com.ticketya.preferencias.client;

import com.ticketya.preferencias.dto.EventoCatalogoDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

/**
 * Consultas a catalogo-service (solo endpoints GET públicos).
 * Si catálogo no responde a tiempo, se devuelve vacío: las recomendaciones salen con menos eventos,
 * pero el endpoint no falla (fallback simple).
 */
@Slf4j
@Component
public class CatalogoClient {

    private final RestClient restClient;

    public CatalogoClient(@Value("${ticketya.catalogo.url}") String catalogoUrl,
                          @Value("${ticketya.catalogo.timeout-ms:2000}") long timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));

        this.restClient = RestClient.builder()
                .baseUrl(catalogoUrl)
                .requestFactory(factory)
                .requestInterceptor((request, body, execution) -> {
                    ServletRequestAttributes attributes =
                            (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
                    if (attributes != null) {
                        String correlationId = attributes.getRequest().getHeader("X-Correlation-Id");
                        if (correlationId != null && !correlationId.isBlank()) {
                            request.getHeaders().set("X-Correlation-Id", correlationId);
                        }
                    }
                    return execution.execute(request, body);
                })
                .build();
    }

    /** Eventos publicados y futuros de un participante. */
    public List<EventoCatalogoDTO> buscarPorParticipante(String participante, int tamanio) {
        return buscar("participante", participante, null, tamanio);
    }

    /** Eventos publicados y futuros de un tipo, opcionalmente en una ciudad. */
    public List<EventoCatalogoDTO> buscarPorTipo(String tipo, String ciudad, int tamanio) {
        return buscar("tipo", tipo, ciudad, tamanio);
    }

    /** Próximos eventos publicados, opcionalmente en una ciudad. */
    public List<EventoCatalogoDTO> proximos(String ciudad, int tamanio) {
        return buscar(null, null, ciudad, tamanio);
    }

    public Optional<EventoCatalogoDTO> obtenerEvento(Long eventoId) {
        try {
            return Optional.ofNullable(restClient.get()
                    .uri("/api/eventos/{id}", eventoId)
                    .retrieve()
                    .body(EventoCatalogoDTO.class));
        } catch (RestClientException e) {
            log.warn("[CATALOGO_NO_DISPONIBLE] No se pudo obtener el evento {}: {}", eventoId, e.getMessage());
            return Optional.empty();
        }
    }

    private List<EventoCatalogoDTO> buscar(String filtro, String valor, String ciudad, int tamanio) {
        String desde = LocalDateTime.now().withNano(0).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        try {
            EventoCatalogoDTO.PaginaEventosDTO pagina = restClient.get()
                    .uri(uri -> {
                        uri.path("/api/eventos")
                                .queryParam("fechaDesde", desde)
                                .queryParam("size", tamanio);
                        if (filtro != null) {
                            uri.queryParam(filtro, valor);
                        }
                        if (ciudad != null && !ciudad.isBlank()) {
                            uri.queryParam("ciudad", ciudad);
                        }
                        return uri.build();
                    })
                    .retrieve()
                    .body(EventoCatalogoDTO.PaginaEventosDTO.class);
            return pagina != null && pagina.getContent() != null ? pagina.getContent() : List.of();
        } catch (RestClientException e) {
            log.warn("[CATALOGO_NO_DISPONIBLE] Búsqueda {}={} ciudad={} falló: {}", filtro, valor, ciudad, e.getMessage());
            return List.of();
        }
    }
}
