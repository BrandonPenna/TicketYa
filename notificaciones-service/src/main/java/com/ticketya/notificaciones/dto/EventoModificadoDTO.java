package com.ticketya.notificaciones.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Lo envía catálogo cuando un evento cambia (suspendido o reactivado): se avisa a quienes tienen entradas. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class EventoModificadoDTO {

    @NotNull
    private Long eventoId;
    private String nombre;

    @NotBlank
    private String detalle;

    @NotBlank
    private String claveIdempotencia;
}
