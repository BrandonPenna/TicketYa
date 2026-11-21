package com.ticketya.preferencias.service;

import com.ticketya.preferencias.client.CatalogoClient;
import com.ticketya.preferencias.dto.EventoCatalogoDTO;
import com.ticketya.preferencias.dto.EventoCoCompradoDTO;
import com.ticketya.preferencias.dto.EventoRecomendadoDTO;
import com.ticketya.preferencias.model.HistorialCompra;
import com.ticketya.preferencias.model.Preferencia;
import com.ticketya.preferencias.repository.HistorialCompraRepository;
import com.ticketya.preferencias.repository.PreferenciaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Recomendaciones simplificadas (Req. 10). Se combinan dos fuentes con un puntaje:
 *
 *  1. Historial ("quienes compraron este evento también compraron..."): se toman los clientes que compraron
 *     alguno de los mismos eventos que yo y se cuenta qué otros eventos compraron. +3 por cada cliente en común.
 *  2. Preferencias: +3 si participa un artista favorito, +1 si es de un tipo que me gusta, +1 si es en mi ciudad.
 *
 * Solo se recomiendan eventos PUBLICADOS y futuros que el cliente todavía no compró.
 * Simplificación: no hay un modelo de machine learning ni pesos aprendidos; los pesos son fijos y se calculan
 * en cada pedido. Alcanza para el volumen del TP y es fácil de explicar y probar.
 */
@Service
@RequiredArgsConstructor
public class RecomendacionService {

    static final int PESO_COCOMPRA = 3;
    static final int PESO_ARTISTA = 3;
    static final int PESO_TIPO = 1;
    static final int PESO_CIUDAD = 1;
    private static final int TAMANIO_BUSQUEDA = 20;

    private final PreferenciaRepository preferenciaRepository;
    private final HistorialCompraRepository historialCompraRepository;
    private final MongoTemplate mongoTemplate;
    private final CatalogoClient catalogoClient;

    public List<EventoRecomendadoDTO> recomendarParaCliente(String clienteId, int limite) {
        Set<Long> comprados = new HashSet<>();
        for (HistorialCompra h : historialCompraRepository.findByClienteId(clienteId)) {
            comprados.add(h.getEventoId());
        }

        Map<Long, EventoRecomendadoDTO> candidatos = new LinkedHashMap<>();

        // 1. Lo que compraron otros clientes con mis mismos eventos
        for (EventoCoCompradoDTO co : eventosCoComprados(comprados, clienteId, comprados, TAMANIO_BUSQUEDA)) {
            catalogoClient.obtenerEvento(co.getEventoId()).ifPresent(evento -> sumar(candidatos, evento,
                    PESO_COCOMPRA * (int) co.getClientes(),
                    co.getClientes() + (co.getClientes() == 1 ? " cliente que compró" : " clientes que compraron")
                            + " tus mismos eventos también " + (co.getClientes() == 1 ? "eligió" : "eligieron") + " este"));
        }

        // 2. Preferencias guardadas
        Optional<Preferencia> pref = preferenciaRepository.findById(clienteId);
        String ciudad = pref.map(Preferencia::getCiudad).orElse(null);
        pref.ifPresent(p -> {
            for (String artista : p.getArtistasFavoritos()) {
                for (EventoCatalogoDTO e : catalogoClient.buscarPorParticipante(artista, TAMANIO_BUSQUEDA)) {
                    sumar(candidatos, e, PESO_ARTISTA, "Participa " + artista + ", uno de tus artistas favoritos");
                }
            }
            for (String tipo : p.getTiposEvento()) {
                for (EventoCatalogoDTO e : catalogoClient.buscarPorTipo(tipo, ciudad, TAMANIO_BUSQUEDA)) {
                    sumar(candidatos, e, PESO_TIPO, "Es de tipo " + tipo + ", que está entre tus preferencias");
                }
            }
        });

        // Sin historial ni preferencias: próximos eventos (en su ciudad si la cargó)
        if (candidatos.isEmpty()) {
            for (EventoCatalogoDTO e : catalogoClient.proximos(ciudad, limite)) {
                sumar(candidatos, e, 0, "Próximo evento" + (ciudad != null ? " en " + ciudad : ""));
            }
        }

        // Bonus por ciudad, se aplica una sola vez por evento
        if (ciudad != null) {
            for (EventoRecomendadoDTO r : candidatos.values()) {
                if (ciudad.equalsIgnoreCase(r.getCiudad())) {
                    r.setPuntaje(r.getPuntaje() + PESO_CIUDAD);
                    r.getMotivos().add("Es en tu ciudad (" + r.getCiudad() + ")");
                }
            }
        }

        return candidatos.values().stream()
                .filter(r -> !comprados.contains(r.getEventoId()))
                .sorted(Comparator.comparingInt(EventoRecomendadoDTO::getPuntaje).reversed()
                        .thenComparing(EventoRecomendadoDTO::getFechaHora,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(limite)
                .toList();
    }

    /** "Quienes compraron entradas para este evento también compraron para..." (sin datos personales). */
    public List<EventoRecomendadoDTO> tambienCompraron(Long eventoId, int limite) {
        List<EventoRecomendadoDTO> resultado = new ArrayList<>();
        for (EventoCoCompradoDTO co : eventosCoComprados(Set.of(eventoId), null, Set.of(eventoId), limite * 2)) {
            catalogoClient.obtenerEvento(co.getEventoId())
                    .filter(this::vigente)
                    .ifPresent(e -> {
                        EventoRecomendadoDTO r = EventoRecomendadoDTO.desde(e);
                        r.setPuntaje((int) co.getClientes());
                        r.getMotivos().add(co.getClientes() + " clientes que compraron este evento también compraron este");
                        resultado.add(r);
                    });
            if (resultado.size() >= limite) {
                break;
            }
        }
        return resultado;
    }

    /**
     * Agregación en MongoDB:
     *   1) clientes que compraron alguno de {@code eventosBase} (sin contar a {@code excluirCliente});
     *   2) entre las compras de esos clientes, agrupar por evento y contar clientes, sin {@code excluirEventos}.
     */
    List<EventoCoCompradoDTO> eventosCoComprados(Collection<Long> eventosBase, String excluirCliente,
                                                 Collection<Long> excluirEventos, int limite) {
        if (eventosBase.isEmpty()) {
            return List.of();
        }
        Criteria compraronLoMismo = Criteria.where("eventoId").in(eventosBase);
        if (excluirCliente != null) {
            compraronLoMismo = compraronLoMismo.and("clienteId").ne(excluirCliente);
        }
        List<String> vecinos = mongoTemplate.findDistinct(
                new Query(compraronLoMismo),
                "clienteId", HistorialCompra.class, String.class);
        if (vecinos.isEmpty()) {
            return List.of();
        }

        Aggregation agregacion = Aggregation.newAggregation(
                Aggregation.match(Criteria.where("clienteId").in(vecinos).and("eventoId").nin(excluirEventos)),
                Aggregation.group("eventoId").count().as("clientes"),
                Aggregation.project("clientes").and("eventoId").previousOperation(),
                Aggregation.sort(Sort.by(Sort.Direction.DESC, "clientes").and(Sort.by("eventoId"))),
                Aggregation.limit(limite));

        return mongoTemplate.aggregate(agregacion, HistorialCompra.class, EventoCoCompradoDTO.class)
                .getMappedResults();
    }

    private void sumar(Map<Long, EventoRecomendadoDTO> candidatos, EventoCatalogoDTO evento, int puntos, String motivo) {
        if (evento == null || evento.getId() == null || !vigente(evento)) {
            return;
        }
        EventoRecomendadoDTO r = candidatos.computeIfAbsent(evento.getId(), id -> EventoRecomendadoDTO.desde(evento));
        r.setPuntaje(r.getPuntaje() + puntos);
        if (!r.getMotivos().contains(motivo)) {
            r.getMotivos().add(motivo);
        }
    }

    private boolean vigente(EventoCatalogoDTO e) {
        return "PUBLICADO".equals(e.getEstado())
                && (e.getFechaHora() == null || e.getFechaHora().isAfter(LocalDateTime.now()));
    }
}
