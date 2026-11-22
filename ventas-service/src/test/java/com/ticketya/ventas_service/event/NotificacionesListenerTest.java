package com.ticketya.ventas_service.event;

import com.ticketya.ventas_service.client.NotificacionesClient;
import com.ticketya.ventas_service.model.NotificacionPendiente;
import com.ticketya.ventas_service.repository.NotificacionPendienteRepository;
import com.ticketya.ventas_service.resiliencia.ServicioExternoNoDisponibleException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificacionesListenerTest {

    @Mock private NotificacionesClient client;
    @Mock private NotificacionPendienteRepository pendientes;
    @InjectMocks private NotificacionesListener listener;

    private final CompraConfirmadaEvent compra = new CompraConfirmadaEvent(15L, "cli-1", 7L, LocalDateTime.now(),
            2, new BigDecimal("2000"), "corr-1");

    @Test
    void siNotificacionesEstaCaidoElAvisoQuedaPendiente() {
        doThrow(new ServicioExternoNoDisponibleException("circuit breaker abierto"))
                .when(client).notificar(any(), anyList(), any(), any(), any(), any(), any());

        listener.alConfirmarCompra(compra);

        verify(pendientes).save(argThat(p -> "compra-15".equals(p.getClaveIdempotencia())
                && "cli-1".equals(p.getDestinatarios())));
    }

    @Test
    void siSeEntregaNoQuedaNadaPendiente() {
        listener.alConfirmarCompra(compra);
        verify(client).notificar(eq("COMPRA_CONFIRMADA"), eq(List.of("cli-1")), anyString(), anyString(), eq(7L),
                eq("compra-15"), eq("corr-1"));
        verify(pendientes, never()).save(any());
    }

    @Test
    void elReintentoProgramadoEntregaYBorraElPendiente() {
        NotificacionPendiente p = NotificacionPendiente.builder().id(1L).tipo("EVENTO_CANCELADO")
                .destinatarios("cli-1,cli-2").titulo("t").mensaje("m").eventoId(7L).claveIdempotencia("cancelado-7").build();
        when(pendientes.findTop50ByOrderByIdAsc()).thenReturn(List.of(p));

        listener.reintentarPendientes();

        verify(client).notificar(eq("EVENTO_CANCELADO"), eq(List.of("cli-1", "cli-2")), any(), any(), anyLong(),
                eq("cancelado-7"), any());
        verify(pendientes).delete(p);
    }
}
