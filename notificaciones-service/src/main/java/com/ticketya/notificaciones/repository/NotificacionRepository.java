package com.ticketya.notificaciones.repository;

import com.ticketya.notificaciones.model.Notificacion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificacionRepository extends JpaRepository<Notificacion, Long> {

    List<Notificacion> findByDestinatarioIdOrderByFechaEnvioDescIdDesc(String destinatarioId);

    boolean existsByClaveIdempotencia(String claveIdempotencia);
}
