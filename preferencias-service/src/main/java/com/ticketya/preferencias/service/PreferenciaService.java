package com.ticketya.preferencias.service;

import com.ticketya.preferencias.dto.CompraRegistradaDTO;
import com.ticketya.preferencias.dto.PreferenciaDTO;
import com.ticketya.preferencias.model.HistorialCompra;
import com.ticketya.preferencias.model.Preferencia;
import com.ticketya.preferencias.model.TipoEvento;
import com.ticketya.preferencias.repository.HistorialCompraRepository;
import com.ticketya.preferencias.repository.PreferenciaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class PreferenciaService {

    private final PreferenciaRepository preferenciaRepository;
    private final HistorialCompraRepository historialCompraRepository;
    private final MongoTemplate mongoTemplate;

    /** Si el cliente nunca guardó nada, devuelve preferencias vacías (no 404). */
    public PreferenciaDTO obtener(String clienteId) {
        return preferenciaRepository.findById(clienteId)
                .map(this::aDTO)
                .orElseGet(PreferenciaDTO::new);
    }

    /** Reemplaza las preferencias del cliente (upsert: crea el documento si no existe). */
    public PreferenciaDTO guardar(String clienteId, PreferenciaDTO dto) {
        Preferencia preferencia = Preferencia.builder()
                .clienteId(clienteId)
                .tiposEvento(dto.getTiposEvento() == null ? new ArrayList<>()
                        : dto.getTiposEvento().stream().filter(Objects::nonNull).distinct().map(Enum::name).toList())
                .artistasFavoritos(limpiar(dto.getArtistasFavoritos()))
                .ciudad(dto.getCiudad() == null || dto.getCiudad().isBlank() ? null : dto.getCiudad().trim())
                .actualizadoEn(LocalDateTime.now())
                .build();
        return aDTO(preferenciaRepository.save(preferencia));
    }

    /**
     * Registra en el historial que el cliente compró para un evento. Es idempotente:
     * si ventas reintenta el aviso, el índice único (clienteId, eventoId) evita el duplicado.
     */
    public boolean registrarCompra(CompraRegistradaDTO dto) {
        if (historialCompraRepository.existsByClienteIdAndEventoId(dto.getClienteId(), dto.getEventoId())) {
            return false;
        }
        try {
            historialCompraRepository.save(HistorialCompra.builder()
                    .clienteId(dto.getClienteId())
                    .eventoId(dto.getEventoId())
                    .fechaCompra(dto.getFechaCompra() != null ? dto.getFechaCompra() : LocalDateTime.now())
                    .build());
            return true;
        } catch (DuplicateKeyException e) {
            // Dos avisos simultáneos de la misma compra: el segundo choca con el índice único y se ignora
            return false;
        }
    }

    /**
     * Clientes que tienen al artista como favorito (sin distinguir mayúsculas) y, si se indica, viven en esa ciudad.
     * Lo va a usar el servicio de notificaciones (Req. 11: "un artista favorito publica un evento en su ciudad").
     */
    public List<String> interesadosEnArtista(String artista, String ciudad) {
        Criteria criteria = Criteria.where("artistasFavoritos").regex(exacto(artista), "i");
        if (ciudad != null && !ciudad.isBlank()) {
            criteria = criteria.and("ciudad").regex(exacto(ciudad), "i");
        }
        Query query = new Query(criteria);
        query.fields().include("_id");
        return mongoTemplate.find(query, Preferencia.class).stream()
                .map(Preferencia::getClienteId)
                .toList();
    }

    private static String exacto(String texto) {
        return "^" + Pattern.quote(texto.trim()) + "$";
    }

    private static List<String> limpiar(List<String> valores) {
        if (valores == null) {
            return new ArrayList<>();
        }
        LinkedHashSet<String> sinRepetidos = new LinkedHashSet<>();
        for (String v : valores) {
            if (v != null && !v.isBlank()) {
                sinRepetidos.add(v.trim());
            }
        }
        return new ArrayList<>(sinRepetidos);
    }

    private PreferenciaDTO aDTO(Preferencia p) {
        return PreferenciaDTO.builder()
                .tiposEvento(p.getTiposEvento() == null ? new ArrayList<>()
                        : p.getTiposEvento().stream().map(TipoEvento::valueOf).toList())
                .artistasFavoritos(p.getArtistasFavoritos() == null ? new ArrayList<>() : p.getArtistasFavoritos())
                .ciudad(p.getCiudad())
                .actualizadoEn(p.getActualizadoEn())
                .build();
    }
}
