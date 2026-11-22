package com.ticketya.ventas_service.event;

import com.ticketya.ventas_service.client.NotificacionesClient;
import com.ticketya.ventas_service.model.NotificacionPendiente;
import com.ticketya.ventas_service.repository.NotificacionPendienteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * Avisa al cliente por email y push (Req. 11) a través de notificaciones-service.
 *  - AFTER_COMMIT + @Async: el aviso sale solo si la operación quedó guardada, y el cliente no lo espera.
 *  - NotificacionesClient reintenta con backoff y corta con circuit breaker si el servicio está caído.
 *  - Fallback: si aun así no se pudo, el aviso se guarda como NotificacionPendiente y una tarea programada lo
 *    reintenta cada minuto hasta entregarlo. La compra o la cancelación nunca se deshacen por esto.
 *    No hay duplicados: notificaciones-service descarta un aviso con una clave que ya recibió.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificacionesListener {

    private final NotificacionesClient notificacionesClient;
    private final NotificacionPendienteRepository pendientes;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alConfirmarCompra(CompraConfirmadaEvent evento) {
        String mensaje = "Tu compra #" + evento.compraId() + " de " + evento.cantidadEntradas()
                + (evento.cantidadEntradas() == 1 ? " entrada" : " entradas") + " por $" + evento.montoTotal()
                + " fue confirmada. Tus códigos QR están en Mis compras.";
        enviar(NotificacionPendiente.builder()
                .tipo("COMPRA_CONFIRMADA")
                .destinatarios(evento.clienteId())
                .titulo("Compra confirmada")
                .mensaje(mensaje)
                .eventoId(evento.eventoId())
                .claveIdempotencia("compra-" + evento.compraId())
                .correlationId(evento.correlationId())
                .build());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alCancelarEvento(EventoCanceladoEvent evento) {
        enviar(NotificacionPendiente.builder()
                .tipo("EVENTO_CANCELADO")
                .destinatarios(String.join(",", evento.clientes()))
                .titulo("Evento cancelado")
                .mensaje("El evento " + evento.eventoId() + " fue cancelado. Ya iniciamos el reintegro del dinero de tus entradas.")
                .eventoId(evento.eventoId())
                .claveIdempotencia("cancelado-" + evento.eventoId())
                .correlationId(evento.correlationId())
                .build());
    }

    /** Reintenta los avisos pendientes. Si el servicio sigue caído corta enseguida (circuit breaker abierto). */
    @Scheduled(fixedDelayString = "${ticketya.notificaciones.reintento-pendientes-ms:60000}",
            initialDelayString = "${ticketya.notificaciones.reintento-pendientes-ms:60000}")
    public void reintentarPendientes() {
        for (NotificacionPendiente p : pendientes.findTop50ByOrderByIdAsc()) {
            try {
                llamar(p);
                pendientes.delete(p);
                log.info("[NOTIFICACION_REENVIADA] correlationId={} tipo={} clave={} intentos={}",
                        p.getCorrelationId(), p.getTipo(), p.getClaveIdempotencia(), p.getIntentos() + 1);
            } catch (RuntimeException e) {
                p.setIntentos(p.getIntentos() + 1);
                pendientes.save(p);
                log.warn("[NOTIFICACION_PENDIENTE] clave={} sigue sin poder enviarse: {}", p.getClaveIdempotencia(), e.getMessage());
                return; // el servicio sigue sin responder: se prueba en el próximo ciclo
            }
        }
    }

    private void enviar(NotificacionPendiente aviso) {
        try {
            llamar(aviso);
            log.info("[NOTIFICACION] correlationId={} tipo={} clave={}",
                    aviso.getCorrelationId(), aviso.getTipo(), aviso.getClaveIdempotencia());
        } catch (RuntimeException e) {
            log.warn("[NOTIFICACION_PENDIENTE] correlationId={} tipo={} clave={} Se guarda para reintentar: {}",
                    aviso.getCorrelationId(), aviso.getTipo(), aviso.getClaveIdempotencia(), e.getMessage());
            guardarPendiente(aviso);
        }
    }

    private void llamar(NotificacionPendiente p) {
        List<String> destinatarios = Arrays.asList(p.getDestinatarios().split(","));
        notificacionesClient.notificar(p.getTipo(), destinatarios, p.getTitulo(), p.getMensaje(), p.getEventoId(),
                p.getClaveIdempotencia(), p.getCorrelationId());
    }

    private void guardarPendiente(NotificacionPendiente aviso) {
        if (pendientes.existsByClaveIdempotencia(aviso.getClaveIdempotencia())) {
            return;
        }
        aviso.setCreada(LocalDateTime.now());
        try {
            pendientes.save(aviso);
        } catch (DataIntegrityViolationException yaEstaba) {
            // otro hilo ya lo guardó
        }
    }
}
