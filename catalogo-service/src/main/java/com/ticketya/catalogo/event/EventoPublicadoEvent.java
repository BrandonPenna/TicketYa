package com.ticketya.catalogo.event;

import java.time.LocalDateTime;
import java.util.List;

/** Se publica al pasar un evento a PUBLICADO: notificaciones avisa a los fans de sus participantes en esa ciudad. */
public record EventoPublicadoEvent(Long eventoId, String nombre, String ciudad, LocalDateTime fechaHora,
                                   List<String> participantes, String correlationId) {
}
