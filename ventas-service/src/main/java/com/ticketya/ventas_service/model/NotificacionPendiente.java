package com.ticketya.ventas_service.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Aviso que no se pudo entregar a notificaciones-service (caído o con el circuit breaker abierto).
 * Queda guardado y una tarea programada lo reintenta hasta que se entregue (patrón outbox simplificado).
 */
@Entity
@Table(name = "notificaciones_pendientes",
        uniqueConstraints = @UniqueConstraint(name = "uk_pendiente_clave", columnNames = "clave_idempotencia"))
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class NotificacionPendiente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String tipo;

    /** Ids de los destinatarios separados por coma. */
    @Column(nullable = false, length = 4000)
    private String destinatarios;

    @Column(nullable = false)
    private String titulo;

    @Column(nullable = false, length = 1000)
    private String mensaje;

    private Long eventoId;

    @Column(name = "clave_idempotencia", nullable = false)
    private String claveIdempotencia;

    private String correlationId;

    private int intentos;

    private LocalDateTime creada;
}
