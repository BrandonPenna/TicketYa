package com.ticketya.ventas_service.fila;

public enum EstadoFila {
    /** El evento no es de alta demanda: se puede reservar directamente. */
    NO_REQUIERE_FILA,
    /** El cliente está esperando su turno. */
    EN_ESPERA,
    /** Es su turno: puede reservar hasta turnoVenceEn. */
    HABILITADO,
    /** No está en la fila (nunca entró, salió o se le venció el turno). */
    FUERA_DE_FILA
}
