package com.ticketya.notificaciones;

import com.ticketya.notificaciones.client.ServiciosInternosClient;
import com.ticketya.notificaciones.repository.NotificacionRepository;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class NotificacionesIntegracionTest {

    private static final String INTERNO = "test-internal-secret";

    @Autowired private MockMvc mockMvc;
    @Autowired private NotificacionRepository repository;
    @MockitoBean private ServiciosInternosClient serviciosInternos;

    @BeforeEach
    void limpiar() {
        repository.deleteAll();
    }

    @Test
    void compraConfirmadaLlegaAlClienteYUnReintentoNoDuplica() throws Exception {
        String body = """
                {"tipo":"COMPRA_CONFIRMADA","destinatarios":["cli-1"],"titulo":"Compra confirmada",
                 "mensaje":"Tus 2 entradas","eventoId":7,"claveIdempotencia":"compra-15"}""";
        for (int i = 0; i < 2; i++) { // el segundo POST simula un reintento de ventas
            mockMvc.perform(post("/internal/notificaciones").header("X-Internal-Token", INTERNO)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isAccepted())
                    .andExpect(jsonPath("$.enviadas").value(i == 0 ? 1 : 0));
        }
        mockMvc.perform(get("/api/notificaciones").header("Authorization", "Bearer " + token("cli-1", "CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].tipo").value("COMPRA_CONFIRMADA"));
        // otro usuario no ve las notificaciones ajenas
        mockMvc.perform(get("/api/notificaciones").header("Authorization", "Bearer " + token("cli-2", "CLIENTE")))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void eventoPublicadoAvisaALosFansDeLaCiudad() throws Exception {
        when(serviciosInternos.clientesInteresadosEnArtista(eq("Soda Stereo"), eq("Tandil")))
                .thenReturn(List.of("fan-1", "fan-2"));
        when(serviciosInternos.clientesInteresadosEnArtista(eq("Charly"), eq("Tandil")))
                .thenReturn(List.of("fan-2"));
        String body = """
                {"eventoId":3,"nombre":"Rock en Tandil","ciudad":"Tandil","fechaHora":"2026-12-20T21:00:00",
                 "participantes":["Soda Stereo","Charly"]}""";
        mockMvc.perform(post("/internal/eventos-publicados").header("X-Internal-Token", INTERNO)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.enviadas").value(2)); // fan-2 recibe uno solo
        assertEquals(2, repository.count());
    }

    @Test
    void eventoModificadoAvisaALosCompradores() throws Exception {
        when(serviciosInternos.compradoresDelEvento(anyLong())).thenReturn(List.of("cli-1", "cli-3"));
        String body = """
                {"eventoId":3,"nombre":"Rock en Tandil","detalle":"El evento fue suspendido",
                 "claveIdempotencia":"suspendido-3-1"}""";
        mockMvc.perform(post("/internal/eventos-modificados").header("X-Internal-Token", INTERNO)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(jsonPath("$.enviadas").value(2));
    }

    @Test
    void siPreferenciasNoRespondeDevuelve503ParaQueCatalogoReintente() throws Exception {
        when(serviciosInternos.clientesInteresadosEnArtista(anyString(), anyString()))
                .thenThrow(new ServiciosInternosClient.ServicioNoDisponibleException("preferencias-service no respondió"));
        mockMvc.perform(post("/internal/eventos-publicados").header("X-Internal-Token", INTERNO)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventoId\":3,\"ciudad\":\"Tandil\",\"participantes\":[\"X\"]}"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void sinTokenInternoNoSePuedeNotificar() throws Exception {
        mockMvc.perform(post("/internal/notificaciones").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/notificaciones")).andExpect(status().isUnauthorized());
    }

    private static String token(String usuarioId, String rol) {
        Instant ahora = Instant.now();
        return Jwts.builder().subject(usuarioId).claim("role", rol)
                .issuedAt(Date.from(ahora)).expiration(Date.from(ahora.plusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor("change-this-in-production-change-this-in-production"
                        .getBytes(StandardCharsets.UTF_8)))
                .compact();
    }
}
