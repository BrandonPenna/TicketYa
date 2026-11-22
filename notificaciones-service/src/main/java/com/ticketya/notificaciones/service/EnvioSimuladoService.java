package com.ticketya.notificaciones.service;

import com.ticketya.notificaciones.model.Notificacion;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Simula el proveedor de email y push (en un sistema real: SendGrid, Firebase Cloud Messaging, etc.).
 * Solo deja el envío en el log; la notificación queda guardada y el usuario la ve en GET /api/notificaciones.
 */
@Slf4j
@Service
public class EnvioSimuladoService {

    public void enviar(Notificacion n) {
        log.info("[EMAIL] para={} tipo={} asunto=\"{}\"", n.getDestinatarioId(), n.getTipo(), n.getTitulo());
        log.info("[PUSH] para={} tipo={} mensaje=\"{}\"", n.getDestinatarioId(), n.getTipo(), n.getMensaje());
    }
}
