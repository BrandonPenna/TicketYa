package com.ticketya.notificaciones.dto;

import com.ticketya.notificaciones.model.TipoNotificacion;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Aviso directo a una lista de usuarios (lo usa ventas: compra confirmada y evento cancelado). */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class NotificacionRequestDTO {

    @NotNull
    private TipoNotificacion tipo;

    @NotEmpty
    private List<String> destinatarios;

    @NotBlank
    private String titulo;

    @NotBlank
    private String mensaje;

    private Long eventoId;

    /** Identifica el aviso (ej. "compra-15"). Junto con el destinatario evita duplicados en los reintentos. */
    @NotBlank
    private String claveIdempotencia;
}
