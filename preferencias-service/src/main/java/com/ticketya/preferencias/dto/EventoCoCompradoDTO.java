package com.ticketya.preferencias.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Resultado de la agregación de MongoDB: un evento y cuántos clientes "vecinos" lo compraron. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class EventoCoCompradoDTO {
    private Long eventoId;
    private long clientes;
}
