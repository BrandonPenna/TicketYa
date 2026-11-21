package com.ticketya.preferencias.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Preferencias de un cliente (Req. 10). Un documento por cliente: el _id es el id del usuario del JWT.
 * Las listas se guardan embebidas en el documento, sin tablas intermedias.
 */
@Document(collection = "preferencias")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Preferencia {

    @Id
    private String clienteId;

    /** Tipos de evento de catalogo-service: RECITAL, TEATRO, DEPORTE, CONFERENCIA... */
    @Builder.Default
    private List<String> tiposEvento = new ArrayList<>();

    /** Artistas, equipos o disertantes favoritos. Indexado para buscar "quiénes siguen a este artista". */
    @Indexed
    @Builder.Default
    private List<String> artistasFavoritos = new ArrayList<>();

    @Indexed
    private String ciudad;

    private LocalDateTime actualizadoEn;
}
