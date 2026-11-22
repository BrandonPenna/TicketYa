package com.ticketya.notificaciones.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Lo envía catálogo al publicar un evento: se avisa a los fans de sus participantes que viven en esa ciudad. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class EventoPublicadoDTO {

    @NotNull
    private Long eventoId;
    private String nombre;
    private String ciudad;
    private LocalDateTime fechaHora;
    private List<String> participantes = new ArrayList<>();
}
