package com.ticketya.ventas_service.event;

import java.util.List;

/** Se publica al procesar la cancelación de un evento, con los clientes a los que se les reintegró dinero. */
public record EventoCanceladoEvent(Long eventoId, List<String> clientes, String correlationId) {
}
