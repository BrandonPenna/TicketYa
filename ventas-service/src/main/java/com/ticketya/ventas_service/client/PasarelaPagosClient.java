package com.ticketya.ventas_service.client;

import com.ticketya.ventas_service.resiliencia.LlamadaResiliente;
import com.ticketya.ventas_service.service.PasarelaPagosMockService;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Único punto por el que ventas habla con la pasarela de pagos. Agrega timeout, reintentos y circuit breaker.
 *
 * Reintentar un cobro es seguro solo porque cada pedido lleva una clave de idempotencia
 * ("reserva-{id}", "devolucion-{id}", ...): si un intento cobró pero la respuesta se perdió, el reintento
 * recibe la misma transacción en lugar de cobrar otra vez.
 */
@Component
public class PasarelaPagosClient {

    private final PasarelaPagosMockService pasarela;
    private final LlamadaResiliente llamada;

    public PasarelaPagosClient(
            PasarelaPagosMockService pasarela,
            @Value("${ticketya.pasarela.timeout-ms:2000}") long timeoutMs,
            @Value("${ticketya.pasarela.intentos:3}") int intentos,
            @Value("${ticketya.pasarela.espera-reintento-ms:200}") long esperaMs,
            @Value("${ticketya.pasarela.circuito-abierto-ms:15000}") long abiertoMs) {
        this.pasarela = pasarela;
        this.llamada = new LlamadaResiliente("pasarela-pagos",
                new LlamadaResiliente.Configuracion(timeoutMs, intentos, esperaMs, 10, 5, 50f, abiertoMs));
    }

    /** Id de la transacción, null si la pasarela rechazó el pago, o ServicioExternoNoDisponibleException. */
    public String procesarPago(String clienteId, BigDecimal monto, String medioPago, String claveIdempotencia) {
        return llamada.ejecutar(() -> pasarela.procesarPago(clienteId, monto, medioPago, claveIdempotencia));
    }

    public String procesarReintegro(String transaccionExternaId, BigDecimal monto, String claveIdempotencia) {
        return llamada.ejecutar(() -> pasarela.procesarReintegro(transaccionExternaId, monto, claveIdempotencia));
    }

    public CircuitBreaker.State estadoCircuito() {
        return llamada.estado();
    }
}
