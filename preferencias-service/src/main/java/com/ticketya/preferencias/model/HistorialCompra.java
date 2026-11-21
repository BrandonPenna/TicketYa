package com.ticketya.preferencias.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

/**
 * Un cliente compró entradas para un evento. Lo informa ventas-service después de cada compra confirmada.
 * El índice único (clienteId, eventoId) hace que registrar dos veces la misma compra no duplique el historial.
 */
@Document(collection = "historial_compras")
@CompoundIndex(name = "uk_cliente_evento", def = "{'clienteId': 1, 'eventoId': 1}", unique = true)
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class HistorialCompra {

    @Id
    private String id;

    private String clienteId;

    private Long eventoId;

    private LocalDateTime fechaCompra;
}
