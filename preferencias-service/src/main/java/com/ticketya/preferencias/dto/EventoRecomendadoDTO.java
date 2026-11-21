package com.ticketya.preferencias.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventoRecomendadoDTO {

    private Long eventoId;
    private String nombre;
    private String tipo;
    private LocalDateTime fechaHora;
    private String lugar;
    private String ciudad;
    private BigDecimal precioDesde;
    @Builder.Default
    private List<String> participantes = new ArrayList<>();

    @Schema(description = "Mayor puntaje = más recomendado", example = "5")
    private int puntaje;

    @Schema(description = "Por qué se recomienda", example = "[\"Participa Banda A, uno de tus artistas favoritos\"]")
    @Builder.Default
    private List<String> motivos = new ArrayList<>();

    public static EventoRecomendadoDTO desde(EventoCatalogoDTO e) {
        return EventoRecomendadoDTO.builder()
                .eventoId(e.getId())
                .nombre(e.getNombre())
                .tipo(e.getTipo())
                .fechaHora(e.getFechaHora())
                .lugar(e.getLugar() != null ? e.getLugar().getNombre() : null)
                .ciudad(e.getLugar() != null ? e.getLugar().getCiudad() : null)
                .precioDesde(e.getPrecioDesde())
                .participantes(e.getParticipantes() != null ? new ArrayList<>(e.getParticipantes()) : new ArrayList<>())
                .build();
    }
}
