package com.ticketya.preferencias.service;

import com.ticketya.preferencias.MongoTestBase;
import com.ticketya.preferencias.client.CatalogoClient;
import com.ticketya.preferencias.dto.CompraRegistradaDTO;
import com.ticketya.preferencias.dto.EventoCatalogoDTO;
import com.ticketya.preferencias.dto.EventoRecomendadoDTO;
import com.ticketya.preferencias.dto.PreferenciaDTO;
import com.ticketya.preferencias.model.TipoEvento;
import com.ticketya.preferencias.repository.HistorialCompraRepository;
import com.ticketya.preferencias.repository.PreferenciaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** Lógica de recomendaciones contra un MongoDB real; el catálogo (otro microservicio) se simula. */
@SpringBootTest
class RecomendacionServiceTest extends MongoTestBase {

    @Autowired private RecomendacionService recomendacionService;
    @Autowired private PreferenciaService preferenciaService;
    @Autowired private PreferenciaRepository preferenciaRepository;
    @Autowired private HistorialCompraRepository historialCompraRepository;
    @MockitoBean private CatalogoClient catalogoClient;

    private final Map<Long, EventoCatalogoDTO> catalogo = Map.of(
            1L, evento(1L, "Recital Banda A", "RECITAL", "Tandil", "PUBLICADO", 10, "Banda A"),
            2L, evento(2L, "Festival Rock", "FESTIVAL", "Tandil", "PUBLICADO", 20, "Banda B"),
            3L, evento(3L, "Obra de teatro", "TEATRO", "Azul", "PUBLICADO", 30, "Elenco"),
            4L, evento(4L, "Partido", "DEPORTE", "Tandil", "PUBLICADO", 40, "Equipo"),
            5L, evento(5L, "Recital cancelado", "RECITAL", "Tandil", "CANCELADO", 50, "Banda A"),
            6L, evento(6L, "Recital pasado", "RECITAL", "Tandil", "PUBLICADO", -5, "Banda A"));

    @BeforeEach
    void preparar() {
        preferenciaRepository.deleteAll();
        historialCompraRepository.deleteAll();
        when(catalogoClient.obtenerEvento(anyLong()))
                .thenAnswer(inv -> Optional.ofNullable(catalogo.get(inv.<Long>getArgument(0))));
        when(catalogoClient.buscarPorParticipante(any(), anyInt())).thenReturn(List.of());
        when(catalogoClient.buscarPorTipo(any(), any(), anyInt())).thenReturn(List.of());
        when(catalogoClient.proximos(any(), anyInt())).thenReturn(List.of());
    }

    private void compra(String cliente, long evento) {
        preferenciaService.registrarCompra(new CompraRegistradaDTO(cliente, evento, LocalDateTime.now()));
    }

    @Test
    void recomiendaLoQueCompraronOtrosClientesConMisMismosEventos() {
        compra("yo", 1L);
        compra("ana", 1L);
        compra("ana", 2L);
        compra("beto", 1L);
        compra("beto", 2L);
        compra("beto", 3L);
        compra("carla", 4L); // no compró nada en común conmigo

        List<EventoRecomendadoDTO> r = recomendacionService.recomendarParaCliente("yo", 10);

        // El 2 lo compraron 2 "vecinos", el 3 uno solo; el 4 no aparece y el 1 ya lo compré
        assertThat(r).extracting(EventoRecomendadoDTO::getEventoId).containsExactly(2L, 3L);
        assertThat(r.get(0).getPuntaje()).isEqualTo(2 * RecomendacionService.PESO_COCOMPRA);
        assertThat(r.get(0).getMotivos().get(0)).contains("2 clientes");
    }

    @Test
    void usaPreferenciasYNoRecomiendaEventosCanceladosNiPasados() {
        preferenciaService.guardar("yo", PreferenciaDTO.builder()
                .artistasFavoritos(List.of("Banda A"))
                .tiposEvento(List.of(TipoEvento.DEPORTE))
                .ciudad("Tandil")
                .build());
        when(catalogoClient.buscarPorParticipante(eq("Banda A"), anyInt()))
                .thenReturn(List.of(catalogo.get(1L), catalogo.get(5L), catalogo.get(6L)));
        when(catalogoClient.buscarPorTipo(eq("DEPORTE"), eq("Tandil"), anyInt()))
                .thenReturn(List.of(catalogo.get(4L)));

        List<EventoRecomendadoDTO> r = recomendacionService.recomendarParaCliente("yo", 10);

        assertThat(r).extracting(EventoRecomendadoDTO::getEventoId).containsExactly(1L, 4L);
        // artista favorito (3) + ciudad (1)
        assertThat(r.get(0).getPuntaje()).isEqualTo(4);
        // tipo (1) + ciudad (1)
        assertThat(r.get(1).getPuntaje()).isEqualTo(2);
        assertThat(r.get(1).getMotivos()).anyMatch(m -> m.contains("tu ciudad"));
    }

    @Test
    void sinHistorialNiPreferenciasDevuelveProximosEventos() {
        when(catalogoClient.proximos(any(), anyInt())).thenReturn(List.of(catalogo.get(3L)));

        assertThat(recomendacionService.recomendarParaCliente("nuevo", 10))
                .extracting(EventoRecomendadoDTO::getEventoId).containsExactly(3L);
    }

    @Test
    void siCatalogoNoRespondeDevuelveListaVaciaSinFallar() {
        compra("yo", 1L);
        compra("ana", 1L);
        compra("ana", 2L);
        when(catalogoClient.obtenerEvento(anyLong())).thenReturn(Optional.empty());

        assertThat(recomendacionService.recomendarParaCliente("yo", 10)).isEmpty();
    }

    @Test
    void tambienCompraronParaUnEvento() {
        compra("ana", 1L);
        compra("ana", 2L);
        compra("beto", 1L);
        compra("beto", 2L);
        compra("beto", 3L);
        compra("carla", 5L);
        compra("carla", 1L); // el 5 está cancelado: no se sugiere

        assertThat(recomendacionService.tambienCompraron(1L, 5))
                .extracting(EventoRecomendadoDTO::getEventoId).containsExactly(2L, 3L);
    }

    @Test
    void registrarDosVecesLaMismaCompraNoDuplicaElHistorial() {
        assertThat(preferenciaService.registrarCompra(new CompraRegistradaDTO("yo", 1L, null))).isTrue();
        assertThat(preferenciaService.registrarCompra(new CompraRegistradaDTO("yo", 1L, null))).isFalse();
        assertThat(historialCompraRepository.findByClienteId("yo")).hasSize(1);
    }

    @Test
    void interesadosEnArtistaSinDistinguirMayusculas() {
        preferenciaService.guardar("ana", PreferenciaDTO.builder()
                .artistasFavoritos(List.of("Banda A")).ciudad("Tandil").build());
        preferenciaService.guardar("beto", PreferenciaDTO.builder()
                .artistasFavoritos(List.of("banda a")).ciudad("Azul").build());
        preferenciaService.guardar("carla", PreferenciaDTO.builder()
                .artistasFavoritos(List.of("Banda A (tributo)")).ciudad("Tandil").build());

        assertThat(preferenciaService.interesadosEnArtista("BANDA A", "tandil")).containsExactly("ana");
        assertThat(preferenciaService.interesadosEnArtista("Banda A", null)).containsExactlyInAnyOrder("ana", "beto");
    }

    private static EventoCatalogoDTO evento(Long id, String nombre, String tipo, String ciudad, String estado,
                                            int diasDesdeHoy, String participante) {
        EventoCatalogoDTO e = new EventoCatalogoDTO();
        e.setId(id);
        e.setNombre(nombre);
        e.setTipo(tipo);
        e.setEstado(estado);
        e.setFechaHora(LocalDateTime.now().plusDays(diasDesdeHoy));
        e.setParticipantes(List.of(participante));
        EventoCatalogoDTO.LugarCatalogoDTO lugar = new EventoCatalogoDTO.LugarCatalogoDTO();
        lugar.setNombre("Lugar " + id);
        lugar.setCiudad(ciudad);
        e.setLugar(lugar);
        return e;
    }
}
