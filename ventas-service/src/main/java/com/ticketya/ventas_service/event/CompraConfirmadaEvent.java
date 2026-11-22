package com.ticketya.ventas_service.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Se publica dentro de confirmarCompra cuando el pago se aprueba.
 * Los listeners lo reciben recién cuando la transacción hizo commit (la compra ya está guardada).
 * El correlationId viaja en el evento porque el listener corre en otro hilo y no tiene el MDC del request.
 */
public record CompraConfirmadaEvent(
        Long compraId,
        String clienteId,
        Long eventoId,
        LocalDateTime fechaCompra,
        int cantidadEntradas,
        BigDecimal montoTotal,
        String correlationId) {
}
