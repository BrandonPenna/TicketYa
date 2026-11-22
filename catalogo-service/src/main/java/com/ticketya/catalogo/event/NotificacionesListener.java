package com.ticketya.catalogo.event;

import com.ticketya.catalogo.client.NotificacionesClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Avisos de catálogo a notificaciones-service (Req. 11), después del commit y en otro hilo:
 * publicar o suspender un evento no espera ni depende de que notificaciones esté funcionando.
 * Si falla aun con los reintentos, queda registrado como [NOTIFICACION_PENDIENTE].
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificacionesListener {

    private final NotificacionesClient notificacionesClient;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alPublicar(EventoPublicadoEvent e) {
        try {
            notificacionesClient.eventoPublicado(e);
            log.info("[NOTIFICACION] correlationId={} evento publicado eventoId={} ciudad={} participantes={}",
                    e.correlationId(), e.eventoId(), e.ciudad(), e.participantes());
        } catch (RuntimeException ex) {
            log.warn("[NOTIFICACION_PENDIENTE] correlationId={} evento publicado eventoId={} No se pudo notificar: {}",
                    e.correlationId(), e.eventoId(), ex.getMessage());
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alModificar(EventoModificadoEvent e) {
        try {
            notificacionesClient.eventoModificado(e);
            log.info("[NOTIFICACION] correlationId={} evento modificado eventoId={} clave={}",
                    e.correlationId(), e.eventoId(), e.claveIdempotencia());
        } catch (RuntimeException ex) {
            log.warn("[NOTIFICACION_PENDIENTE] correlationId={} evento modificado eventoId={} clave={} No se pudo notificar: {}",
                    e.correlationId(), e.eventoId(), e.claveIdempotencia(), ex.getMessage());
        }
    }
}
