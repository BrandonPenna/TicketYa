package com.ticketya.ventas_service.client;

import com.ticketya.ventas_service.config.TrazabilidadHttpFilter;
import com.ticketya.ventas_service.event.CompraConfirmadaEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/** Llamadas internas a preferencias-service (con la credencial X-Internal-Token). */
@Component
public class PreferenciasClient {

    private final RestClient restClient;

    public PreferenciasClient(
            @Value("${ticketya.preferencias.url:http://localhost:8083}") String preferenciasUrl,
            @Value("${ticketya.preferencias.timeout-ms:2000}") long timeoutMs,
            @Value("${ticketya.internal.secret}") String internalSecret) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));
        this.restClient = RestClient.builder()
                .baseUrl(preferenciasUrl)
                .requestFactory(factory)
                .defaultHeader("X-Internal-Token", internalSecret)
                .build();
    }

    /** Agrega la compra al historial que usan las recomendaciones. El endpoint es idempotente. */
    public void registrarCompra(CompraConfirmadaEvent evento) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("clienteId", evento.clienteId());
        body.put("eventoId", evento.eventoId());
        body.put("fechaCompra", evento.fechaCompra());

        restClient.post()
                .uri("/internal/compras")
                .headers(h -> {
                    if (evento.correlationId() != null) {
                        h.set(TrazabilidadHttpFilter.CORRELATION_ID_HEADER, evento.correlationId());
                    }
                })
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }
}
