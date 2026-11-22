package com.ticketya.ventas_service.fila;

import java.time.LocalDateTime;

/**
 * Lo que ve el cliente mientras espera. El front consulta GET /api/fila/eventos/{id} cada pocos segundos.
 *
 * @param posicion               1 = el próximo en pasar (solo EN_ESPERA)
 * @param esperaEstimadaSegundos estimación según el tamaño de tanda y el intervalo (solo EN_ESPERA)
 * @param turnoVenceEn           hasta cuándo puede reservar (solo HABILITADO)
 */
public record EstadoFilaDTO(Long eventoId, EstadoFila estado, Long posicion, Long totalEnEspera,
                            Long esperaEstimadaSegundos, LocalDateTime turnoVenceEn) {

    static EstadoFilaDTO sin(Long eventoId, EstadoFila estado) {
        return new EstadoFilaDTO(eventoId, estado, null, null, null, null);
    }
}
