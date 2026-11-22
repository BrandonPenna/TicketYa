package com.ticketya.ventas_service.service;

import com.ticketya.ventas_service.resiliencia.ServicioExternoNoDisponibleException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Simula la pasarela de pagos EXTERNA (como Mercado Pago). Representa al otro sistema, no a nuestro código:
 * VentasServices nunca la llama directo, sino a través de PasarelaPagosClient (timeouts, reintentos, circuit breaker).
 *
 * Para probar la resiliencia se puede simular:
 *  - medioPago "RECHAZAR": la pasarela rechaza el pago (respuesta válida, no es una falla).
 *  - medioPago "PASARELA_CAIDA": la pasarela no responde (error de conexión).
 *  - medioPago "PASARELA_LENTA": la pasarela tarda 5 s (más que el timeout).
 *  - ticketya.pasarela.porcentaje-fallas / latencia-ms: fallas al azar y demora fija para la prueba de carga.
 *
 * Es idempotente como las pasarelas reales: si llega dos veces el mismo pedido con la misma clave de idempotencia
 * (por ejemplo, un reintento después de un timeout en el que el cobro sí se hizo), devuelve la MISMA transacción
 * y no cobra dos veces.
 */
@Service
public class PasarelaPagosMockService {

    private final Map<String, String> pagosPorClave = new ConcurrentHashMap<>();
    private final Map<String, String> reintegrosPorClave = new ConcurrentHashMap<>();
    private final int porcentajeFallas;
    private final long latenciaMs;

    public PasarelaPagosMockService(
            @Value("${ticketya.pasarela.porcentaje-fallas:0}") int porcentajeFallas,
            @Value("${ticketya.pasarela.latencia-ms:0}") long latenciaMs) {
        this.porcentajeFallas = porcentajeFallas;
        this.latenciaMs = latenciaMs;
    }

    /** Devuelve el id de la transacción, o null si el pago fue rechazado. */
    public String procesarPago(String clienteId, BigDecimal montoTotal, String medioPago, String claveIdempotencia) {
        simularRed(medioPago);
        if ("RECHAZAR".equalsIgnoreCase(medioPago)) {
            return null;
        }
        return pagosPorClave.computeIfAbsent(claveIdempotencia,
                clave -> "PAY-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    }

    /** Devuelve el id de la transacción de reintegro. */
    public String procesarReintegro(String transaccionExternaId, BigDecimal monto, String claveIdempotencia) {
        if (transaccionExternaId == null || transaccionExternaId.isBlank()) {
            throw new IllegalArgumentException("La transacción original es obligatoria");
        }
        if (monto == null || monto.signum() < 0) {
            throw new IllegalArgumentException("El monto del reintegro no puede ser negativo");
        }
        simularRed(null);
        return reintegrosPorClave.computeIfAbsent(claveIdempotencia,
                clave -> "REF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
    }

    private void simularRed(String medioPago) {
        long demora = "PASARELA_LENTA".equalsIgnoreCase(medioPago) ? 5000 : latenciaMs;
        if (demora > 0) {
            try {
                Thread.sleep(demora);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ServicioExternoNoDisponibleException("Llamada a la pasarela cancelada", e);
            }
        }
        if ("PASARELA_CAIDA".equalsIgnoreCase(medioPago)
                || (porcentajeFallas > 0 && ThreadLocalRandom.current().nextInt(100) < porcentajeFallas)) {
            throw new ServicioExternoNoDisponibleException("Connection refused: pasarela de pagos");
        }
    }
}
