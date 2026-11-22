package com.ticketya.ventas_service.fila;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Prueba la fila contra un Redis real (Testcontainers). Si no hay Docker, el test se saltea.
 * Tanda de 2 y tope de 3 habilitados a la vez, para ver el orden y el límite con pocos clientes.
 */
@Testcontainers(disabledWithoutDocker = true)
class FilaVirtualRedisTest {

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    private static LettuceConnectionFactory conexion;
    private static StringRedisTemplate redis;
    private FilaVirtualService fila;

    @BeforeAll
    static void conectar() {
        conexion = new LettuceConnectionFactory(new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379)));
        conexion.afterPropertiesSet();
        redis = new StringRedisTemplate(conexion);
    }

    @AfterAll
    static void desconectar() {
        conexion.destroy();
    }

    @BeforeEach
    void limpiar() {
        redis.getConnectionFactory().getConnection().serverCommands().flushAll();
        fila = new FilaVirtualService(redis, 2, 5000, 10, 3);
    }

    @Test
    void respetaElOrdenDeLlegadaYPasaDeATandas() {
        for (String c : List.of("ana", "beto", "caro", "dani")) fila.entrar(1L, c);

        EstadoFilaDTO dani = fila.estado(1L, "dani");
        assertEquals(EstadoFila.EN_ESPERA, dani.estado());
        assertEquals(4, dani.posicion());
        assertEquals(10, dani.esperaEstimadaSegundos()); // 2 tandas de 5 s

        assertEquals(2, fila.avanzar(1L));
        assertTrue(fila.estaHabilitado(1L, "ana"));
        assertTrue(fila.estaHabilitado(1L, "beto"));
        assertFalse(fila.estaHabilitado(1L, "caro"));
        assertEquals(1, fila.estado(1L, "caro").posicion());
        assertNotNull(fila.estado(1L, "ana").turnoVenceEn());
    }

    @Test
    void volverAEntrarNoTeMandaAlFinal() {
        fila.entrar(1L, "ana");
        fila.entrar(1L, "beto");
        fila.entrar(1L, "ana");
        assertEquals(1, fila.estado(1L, "ana").posicion());
        assertEquals(2, fila.estado(1L, "ana").totalEnEspera());
    }

    @Test
    void nuncaHayMasHabilitadosQueElTope() {
        for (int i = 0; i < 10; i++) fila.entrar(1L, "c" + i);
        fila.avanzar(1L); // 2
        fila.avanzar(1L); // 3: el tope
        assertEquals(0, fila.avanzar(1L));
        // cuando uno compra libera su lugar y pasa el siguiente
        fila.liberarTurno(1L, "c0");
        assertEquals(1, fila.avanzar(1L));
        assertTrue(fila.estaHabilitado(1L, "c3"));
    }

    @Test
    void cadaEventoTieneSuPropiaFila() {
        fila.entrar(1L, "ana");
        fila.entrar(2L, "beto");
        assertEquals(1, fila.estado(2L, "beto").posicion());
        assertEquals(EstadoFila.FUERA_DE_FILA, fila.estado(2L, "ana").estado());
    }

    @Test
    void milClientesSimultaneosQuedanTodosEnLaFilaUnaSolaVez() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(50);
        List<Future<?>> futuros = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            String cliente = "cli-" + (i % 800); // 200 clientes entran dos veces
            futuros.add(pool.submit(() -> fila.entrar(7L, cliente)));
        }
        for (Future<?> f : futuros) f.get();
        pool.shutdown();
        assertEquals(800, fila.estado(7L, "cli-0").totalEnEspera());
    }
}
