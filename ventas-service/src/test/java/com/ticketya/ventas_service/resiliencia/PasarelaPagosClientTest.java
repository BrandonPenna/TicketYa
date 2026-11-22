package com.ticketya.ventas_service.resiliencia;

import com.ticketya.ventas_service.client.PasarelaPagosClient;
import com.ticketya.ventas_service.service.PasarelaPagosMockService;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Timeout, reintentos, circuit breaker e idempotencia de la llamada a la pasarela de pagos. */
class PasarelaPagosClientTest {

    private static final BigDecimal MONTO = new BigDecimal("1000");

    // timeout 300 ms, 3 intentos, 10 ms entre intentos, circuito abierto 60 s
    private PasarelaPagosClient cliente(PasarelaPagosMockService pasarela) {
        return new PasarelaPagosClient(pasarela, 300, 3, 10, 60_000);
    }

    @Test
    void reintentaUnaFallaTransitoriaYTermina() {
        PasarelaPagosMockService pasarela = mock(PasarelaPagosMockService.class);
        when(pasarela.procesarPago(any(), any(), any(), any()))
                .thenThrow(new ServicioExternoNoDisponibleException("Connection reset"))
                .thenThrow(new ServicioExternoNoDisponibleException("Connection reset"))
                .thenReturn("PAY-OK");

        assertEquals("PAY-OK", cliente(pasarela).procesarPago("c", MONTO, "TARJETA", "reserva-1"));
        verify(pasarela, times(3)).procesarPago(any(), any(), any(), any());
    }

    @Test
    void unRechazoDelPagoNoSeReintenta() {
        PasarelaPagosMockService pasarela = mock(PasarelaPagosMockService.class);
        when(pasarela.procesarPago(any(), any(), any(), any())).thenReturn(null);

        assertNull(cliente(pasarela).procesarPago("c", MONTO, "RECHAZAR", "reserva-1"));
        verify(pasarela, times(1)).procesarPago(any(), any(), any(), any());
    }

    @Test
    void cortaPorTimeoutCuandoLaPasarelaTarda() {
        PasarelaPagosClient cliente = cliente(new PasarelaPagosMockService(0, 0));

        long inicio = System.currentTimeMillis();
        assertThrows(ServicioExternoNoDisponibleException.class,
                () -> cliente.procesarPago("c", MONTO, "PASARELA_LENTA", "reserva-1"));
        long duracion = System.currentTimeMillis() - inicio;

        // 3 intentos de 300 ms + esperas cortas: muy lejos de los 5 s que tarda la pasarela "lenta"
        assertTrue(duracion < 2500, "Tardó " + duracion + " ms");
    }

    @Test
    void elCircuitBreakerSeAbreYDejaDeLlamarALaPasarela() {
        AtomicInteger llamadas = new AtomicInteger();
        PasarelaPagosMockService pasarela = mock(PasarelaPagosMockService.class);
        when(pasarela.procesarPago(any(), any(), any(), any())).thenAnswer(inv -> {
            llamadas.incrementAndGet();
            throw new ServicioExternoNoDisponibleException("Connection refused");
        });
        PasarelaPagosClient cliente = cliente(pasarela);

        // 2 pedidos x 3 intentos = 6 fallas: supera el mínimo de 5 llamadas con 100% de error
        for (int i = 0; i < 2; i++) {
            assertThrows(ServicioExternoNoDisponibleException.class,
                    () -> cliente.procesarPago("c", MONTO, "TARJETA", "reserva-x"));
        }
        assertEquals(CircuitBreaker.State.OPEN, cliente.estadoCircuito());

        int antes = llamadas.get();
        ServicioExternoNoDisponibleException e = assertThrows(ServicioExternoNoDisponibleException.class,
                () -> cliente.procesarPago("c", MONTO, "TARJETA", "reserva-y"));
        assertTrue(e.getMessage().contains("circuit breaker abierto"));
        assertEquals(antes, llamadas.get(), "Con el circuito abierto no se llama a la pasarela");
    }

    @Test
    void laMismaClaveDeIdempotenciaNoCobraDosVeces() {
        PasarelaPagosMockService pasarela = new PasarelaPagosMockService(0, 0);

        String primero = pasarela.procesarPago("c", MONTO, "TARJETA", "reserva-7");
        String reintento = pasarela.procesarPago("c", MONTO, "TARJETA", "reserva-7");
        String otraReserva = pasarela.procesarPago("c", MONTO, "TARJETA", "reserva-8");

        assertEquals(primero, reintento);
        assertNotEquals(primero, otraReserva);
    }
}
