package com.ticketya.ventas_service.resiliencia;

import com.sun.net.httpserver.HttpServer;
import com.ticketya.ventas_service.client.NotificacionesClient;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpClientErrorException;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Prueba la resiliencia contra un notificaciones-service de mentira (un servidor HTTP local). */
class NotificacionesClientTest {

    private HttpServer servidor;
    private final AtomicInteger llamadas = new AtomicInteger();
    private volatile int fallasAntesDeResponder;
    private volatile int codigoFalla = 503;

    @BeforeEach
    void levantar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        servidor.createContext("/internal/notificaciones", ex -> {
            int n = llamadas.incrementAndGet();
            ex.getRequestBody().readAllBytes();
            int codigo = n <= fallasAntesDeResponder ? codigoFalla : 202;
            ex.sendResponseHeaders(codigo, -1);
            ex.close();
        });
        servidor.start();
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
    }

    private NotificacionesClient cliente(String url) {
        return new NotificacionesClient(url, 300, 3, 10, 60_000, "secreto");
    }

    private void notificar(NotificacionesClient c) {
        c.notificar("COMPRA_CONFIRMADA", List.of("cli-1"), "Compra", "ok", 1L, "compra-1", "corr-1");
    }

    private String url() {
        return "http://localhost:" + servidor.getAddress().getPort();
    }

    @Test
    void reintentaLos503YTermina() {
        fallasAntesDeResponder = 2;
        notificar(cliente(url()));
        assertEquals(3, llamadas.get());
    }

    @Test
    void unErrorDelPedidoNoSeReintenta() {
        fallasAntesDeResponder = 99;
        codigoFalla = 400;
        assertThrows(HttpClientErrorException.class, () -> notificar(cliente(url())));
        assertEquals(1, llamadas.get());
    }

    @Test
    void conElServicioCaidoElCircuitoSeAbreYDejaDeLlamar() {
        fallasAntesDeResponder = 999;
        NotificacionesClient c = cliente(url());
        for (int i = 0; i < 2; i++) { // 2 avisos x 3 intentos = 6 fallas: supera el mínimo de 5
            assertThrows(ServicioExternoNoDisponibleException.class, () -> notificar(c));
        }
        assertEquals(CircuitBreaker.State.OPEN, c.estadoCircuito());
        int antes = llamadas.get();
        assertThrows(ServicioExternoNoDisponibleException.class, () -> notificar(c));
        assertEquals(antes, llamadas.get(), "Con el circuito abierto no se llama al servicio");
    }

    @Test
    void sinServicioLevantadoFallaComoNoDisponible() {
        servidor.stop(0);
        assertThrows(ServicioExternoNoDisponibleException.class, () -> notificar(cliente(url())));
    }
}
