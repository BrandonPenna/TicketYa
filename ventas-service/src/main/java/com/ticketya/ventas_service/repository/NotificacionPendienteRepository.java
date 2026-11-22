package com.ticketya.ventas_service.repository;

import com.ticketya.ventas_service.model.NotificacionPendiente;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificacionPendienteRepository extends JpaRepository<NotificacionPendiente, Long> {

    List<NotificacionPendiente> findTop50ByOrderByIdAsc();

    boolean existsByClaveIdempotencia(String claveIdempotencia);
}
