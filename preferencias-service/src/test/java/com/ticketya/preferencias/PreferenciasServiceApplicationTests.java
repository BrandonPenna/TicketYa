package com.ticketya.preferencias;

import com.ticketya.preferencias.client.CatalogoClient;
import com.ticketya.preferencias.repository.HistorialCompraRepository;
import com.ticketya.preferencias.repository.PreferenciaRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Seguridad de cada endpoint por rol + guardado real en MongoDB. */
@SpringBootTest
@AutoConfigureMockMvc
class PreferenciasServiceApplicationTests extends MongoTestBase {

    private static final String INTERNAL = "test-internal-secret";

    @Autowired private MockMvc mockMvc;
    @Autowired private PreferenciaRepository preferenciaRepository;
    @Autowired private HistorialCompraRepository historialCompraRepository;
    @MockitoBean private CatalogoClient catalogoClient;

    @BeforeEach
    void limpiar() {
        preferenciaRepository.deleteAll();
        historialCompraRepository.deleteAll();
        when(catalogoClient.proximos(any(), anyInt())).thenReturn(List.of());
    }

    private String token(String usuarioId, String rol) {
        Instant ahora = Instant.now();
        return "Bearer " + Jwts.builder()
                .subject(usuarioId)
                .claim("role", rol)
                .issuedAt(Date.from(ahora))
                .expiration(Date.from(ahora.plusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(
                        "change-this-in-production-change-this-in-production".getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    @Test
    void sinTokenRechazaPreferencias() throws Exception {
        mockMvc.perform(get("/api/preferencias")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/recomendaciones")).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenInvalidoDevuelve401() throws Exception {
        mockMvc.perform(get("/api/preferencias").header("Authorization", "Bearer basura"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void soloElClientePuedeUsarPreferenciasYRecomendaciones() throws Exception {
        for (String rol : List.of("ORGANIZADOR", "ADMIN", "PERSONAL_ACCESO")) {
            mockMvc.perform(get("/api/preferencias").header("Authorization", token("u-1", rol)))
                    .andExpect(status().isForbidden());
            mockMvc.perform(put("/api/preferencias").header("Authorization", token("u-1", rol))
                            .contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/recomendaciones").header("Authorization", token("u-1", rol)))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/api/recomendaciones").header("Authorization", token("cliente-1", "CLIENTE")))
                .andExpect(status().isOk());
    }

    @Test
    void clienteGuardaYLeeSusPreferenciasEnMongo() throws Exception {
        mockMvc.perform(put("/api/preferencias").header("Authorization", token("cliente-1", "CLIENTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tiposEvento\":[\"RECITAL\",\"RECITAL\"],\"artistasFavoritos\":[\" Banda A \",\"\"],\"ciudad\":\"Tandil\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tiposEvento.length()").value(1))
                .andExpect(jsonPath("$.artistasFavoritos[0]").value("Banda A"));

        // Cada cliente ve solo lo suyo: el id sale del JWT, no de un parámetro
        mockMvc.perform(get("/api/preferencias").header("Authorization", token("cliente-2", "CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.artistasFavoritos.length()").value(0));

        assertThat(preferenciaRepository.findById("cliente-1")).get()
                .satisfies(p -> assertThat(p.getCiudad()).isEqualTo("Tandil"));
    }

    @Test
    void tipoDeEventoInvalidoDevuelve400() throws Exception {
        mockMvc.perform(put("/api/preferencias").header("Authorization", token("cliente-1", "CLIENTE"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tiposEvento\":[\"CUMBIA\"]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void tambienCompraronEsPublico() throws Exception {
        mockMvc.perform(get("/api/recomendaciones/eventos/1")).andExpect(status().isOk());
    }

    @Test
    void endpointInternoExigeCredencialYEsIdempotente() throws Exception {
        String compra = "{\"clienteId\":\"cliente-1\",\"eventoId\":7}";
        mockMvc.perform(post("/internal/compras").contentType(MediaType.APPLICATION_JSON).content(compra))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/internal/compras").header("X-Internal-Token", "otra")
                        .contentType(MediaType.APPLICATION_JSON).content(compra))
                .andExpect(status().isUnauthorized());
        // Con un JWT de cliente tampoco alcanza
        mockMvc.perform(post("/internal/compras").header("Authorization", token("cliente-1", "CLIENTE"))
                        .contentType(MediaType.APPLICATION_JSON).content(compra))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/internal/compras").header("X-Internal-Token", INTERNAL)
                        .contentType(MediaType.APPLICATION_JSON).content(compra))
                .andExpect(status().isCreated());
        // ventas reintenta el aviso: no se duplica
        mockMvc.perform(post("/internal/compras").header("X-Internal-Token", INTERNAL)
                        .contentType(MediaType.APPLICATION_JSON).content(compra))
                .andExpect(status().isOk());
        assertThat(historialCompraRepository.findByClienteId("cliente-1")).hasSize(1);
    }
}
