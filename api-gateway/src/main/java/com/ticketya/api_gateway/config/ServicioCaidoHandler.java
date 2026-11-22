package com.ticketya.api_gateway.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;
import java.net.URI;

/**
 * Si el microservicio de destino está caído o no responde, el gateway contesta 503 con un mensaje claro
 * (formato ProblemDetail, igual que los servicios) en lugar de un 500 genérico.
 */
@Slf4j
@RestControllerAdvice
public class ServicioCaidoHandler {

    @ExceptionHandler({IOException.class, org.springframework.web.client.ResourceAccessException.class})
    public ProblemDetail servicioNoDisponible(Exception e, HttpServletRequest request) {
        log.warn("[GATEWAY_SERVICIO_CAIDO] {} {} -> {}", request.getMethod(), request.getRequestURI(), e.toString());
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "El servicio que atiende " + request.getRequestURI() + " no está disponible en este momento. Probá de nuevo en unos segundos.");
        problema.setTitle("Service Unavailable");
        problema.setInstance(URI.create(request.getRequestURI()));
        return problema;
    }
}
