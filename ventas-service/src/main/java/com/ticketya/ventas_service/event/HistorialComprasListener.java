package com.ticketya.ventas_service.event;

import com.ticketya.ventas_service.client.PreferenciasClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClientException;

/**
 * Avisa a preferencias-service cada compra confirmada (fire-and-forget).
 *  - AFTER_COMMIT: solo se avisa si la compra quedó guardada.
 *  - @Async: corre en otro hilo, así el cliente no espera a preferencias para recibir sus entradas.
 *  - Si preferencias está caído se registra el error y la compra NO se ve afectada: el historial
 *    es un dato secundario (consistencia eventual).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HistorialComprasListener {

    private final PreferenciasClient preferenciasClient;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alConfirmarCompra(CompraConfirmadaEvent evento) {
        try {
            preferenciasClient.registrarCompra(evento);
            log.info("[HISTORIAL_COMPRA] correlationId={} compraId={} clienteId={} eventoId={} registrada en preferencias",
                    evento.correlationId(), evento.compraId(), evento.clienteId(), evento.eventoId());
        } catch (RestClientException e) {
            log.warn("[HISTORIAL_COMPRA_FALLIDO] correlationId={} compraId={} No se pudo avisar a preferencias: {}",
                    evento.correlationId(), evento.compraId(), e.getMessage());
        }
    }
}
