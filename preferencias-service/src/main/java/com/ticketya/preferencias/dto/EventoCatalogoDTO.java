package com.ticketya.preferencias.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Los campos del evento de catalogo-service que usa este servicio. */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class EventoCatalogoDTO {

    private Long id;
    private String nombre;
    private String tipo;
    private String estado;
    private LocalDateTime fechaHora;
    private BigDecimal precioDesde;
    private List<String> participantes = new ArrayList<>();
    private LugarCatalogoDTO lugar;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class LugarCatalogoDTO {
        private Long id;
        private String nombre;
        private String ciudad;
    }

    /** Página que devuelve GET /api/eventos (solo interesa el contenido). */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PaginaEventosDTO {
        private List<EventoCatalogoDTO> content = new ArrayList<>();
    }
}
