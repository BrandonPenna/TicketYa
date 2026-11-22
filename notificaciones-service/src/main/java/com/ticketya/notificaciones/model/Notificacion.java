package com.ticketya.notificaciones.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Una notificación enviada a un usuario (por email y push simulados).
 * clave_idempotencia es UNIQUE: si quien llama reintenta el mismo aviso, no se manda dos veces.
 */
@Entity
@Table(name = "notificaciones",
        uniqueConstraints = @UniqueConstraint(name = "uk_notificacion_clave", columnNames = "clave_idempotencia"),
        indexes = @Index(name = "ix_notificacion_destinatario", columnList = "destinatario_id"))
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class Notificacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "destinatario_id", nullable = false)
    private String destinatarioId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoNotificacion tipo;

    @Column(nullable = false)
    private String titulo;

    @Column(nullable = false, length = 1000)
    private String mensaje;

    private Long eventoId;

    @Column(name = "clave_idempotencia", nullable = false)
    private String claveIdempotencia;

    @Column(nullable = false)
    private LocalDateTime fechaEnvio;
}
