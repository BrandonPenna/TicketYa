package com.ticketya.ventas_service.concurrencia;

import com.ticketya.ventas_service.client.CatalogoClient;
import com.ticketya.ventas_service.client.PreferenciasClient;
import com.ticketya.ventas_service.dto.EventoCatalogoDTO;
import com.ticketya.ventas_service.repository.CupoSectorRepository;
import com.ticketya.ventas_service.repository.EntradaRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * Igual que DobleVentaConcurrenteTest pero entrando por HTTP (MockMvc), como en producción.
 * Así se incluye el EntityManager abierto durante todo el request (open-in-view).
 *
 * Este test encontró un bug: el pedido que creaba la fila de cupo la dejaba cargada en su EntityManager,
 * y el SELECT ... FOR UPDATE posterior le devolvía esa copia vieja (ocupados = 0), así que un Campo con
 * capacidad 1 llegaba a vender 2 lugares. Se repite con varios sectores nuevos porque el problema depende
 * del orden en que llegan los hilos.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DobleVentaHttpConcurrenteTest {

    private static final int CLIENTES = 40;
    private static final long EVENTO = 99L;

    @Autowired private MockMvc mockMvc;
    @Autowired private EntradaRepository entradaRepository;
    @Autowired private CupoSectorRepository cupoSectorRepository;

    @MockitoBean private CatalogoClient catalogoClient;
    @MockitoBean private PreferenciasClient preferenciasClient;

    @BeforeEach
    void preparar() {
        EventoCatalogoDTO evento = new EventoCatalogoDTO();
        evento.setFechaHora(LocalDateTime.now().plusDays(30));
        when(catalogoClient.obtenerEvento(anyLong())).thenReturn(evento);
    }

    // Campo nuevo (todavía sin fila de cupo) con capacidad 1: de 40 clientes simultáneos, solo 1 entra.
    @ParameterizedTest
    @ValueSource(longs = {501, 502, 503, 504, 505})
    void ultimoLugarDeUnCampoNuevoPorHttp(long sector) throws Exception {
        String body = "{\"eventoId\":" + EVENTO + ",\"sectorId\":" + sector + ",\"esNumerado\":false,"
                + "\"capacidadMaximaSector\":1,\"asientos\":[{\"precio\":1000}]}";

        ExecutorService pool = Executors.newFixedThreadPool(CLIENTES);
        CountDownLatch largada = new CountDownLatch(1);
        Map<Integer, Integer> porCodigo = new ConcurrentHashMap<>();
        List<Future<?>> futuros = new ArrayList<>();
        for (int i = 0; i < CLIENTES; i++) {
            String token = token("cliente-" + sector + "-" + i);
            futuros.add(pool.submit(() -> {
                largada.await();
                int codigo = mockMvc.perform(post("/api/reservas")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andReturn().getResponse().getStatus();
                porCodigo.merge(codigo, 1, Integer::sum);
                return null;
            }));
        }
        largada.countDown();
        for (Future<?> f : futuros) f.get(60, TimeUnit.SECONDS);
        pool.shutdown();

        assertEquals(Map.of(201, 1, 409, CLIENTES - 1), porCodigo,
                "Debe haber exactamente 1 reserva (201) y el resto rechazos por falta de lugar (409)");
        assertEquals(1, cupoSectorRepository.findAll().stream()
                .filter(c -> c.getSectorId() == sector).findFirst().orElseThrow().getOcupados());
        assertEquals(1, entradaRepository.findAll().stream()
                .filter(e -> e.getSectorId() == sector).count());
    }

    private static String token(String usuarioId) {
        Instant ahora = Instant.now();
        return Jwts.builder()
                .subject(usuarioId)
                .claim("role", "CLIENTE")
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(ahora.plusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(
                        "change-this-in-production-change-this-in-production".getBytes(StandardCharsets.UTF_8)))
                .compact();
    }
}
