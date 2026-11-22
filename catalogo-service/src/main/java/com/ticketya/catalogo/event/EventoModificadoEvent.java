package com.ticketya.catalogo.event;

/**
 * Se publica cuando cambia un evento que ya tiene compradores (suspensión o reactivación).
 * claveIdempotencia identifica ESTE cambio: los reintentos la repiten, un cambio nuevo usa otra.
 */
public record EventoModificadoEvent(Long eventoId, String nombre, String detalle, String claveIdempotencia,
                                    String correlationId) {
}
