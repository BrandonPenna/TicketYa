package com.ticketya.notificaciones.controller;

import com.ticketya.notificaciones.client.ServiciosInternosClient;
import com.ticketya.notificaciones.dto.EventoModificadoDTO;
import com.ticketya.notificaciones.dto.EventoPublicadoDTO;
import com.ticketya.notificaciones.dto.NotificacionRequestDTO;
import com.ticketya.notificaciones.service.NotificacionService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Lo llaman ventas y catálogo con X-Internal-Token. El gateway no lo expone. Todos son idempotentes. */
@Hidden
@RestController
@RequestMapping("/internal")
@RequiredArgsConstructor
public class InternoController {

    private final NotificacionService notificacionService;

    @PostMapping("/notificaciones")
    public ResponseEntity<Map<String, Integer>> notificar(@Valid @RequestBody NotificacionRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("enviadas", notificacionService.notificar(dto)));
    }

    @PostMapping("/eventos-publicados")
    public ResponseEntity<Map<String, Integer>> eventoPublicado(@Valid @RequestBody EventoPublicadoDTO dto) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("enviadas", notificacionService.eventoPublicado(dto)));
    }

    @PostMapping("/eventos-modificados")
    public ResponseEntity<Map<String, Integer>> eventoModificado(@Valid @RequestBody EventoModificadoDTO dto) {
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of("enviadas", notificacionService.eventoModificado(dto)));
    }

    @ExceptionHandler(ServiciosInternosClient.ServicioNoDisponibleException.class)
    public ProblemDetail servicioNoDisponible(ServiciosInternosClient.ServicioNoDisponibleException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }
}
