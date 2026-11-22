package com.ticketya.ventas_service.fila;

import com.ticketya.ventas_service.client.CatalogoClient;
import com.ticketya.ventas_service.dto.EventoCatalogoDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@Tag(name = "Fila virtual", description = "Orden de llegada para eventos de alta demanda (Req. 6)")
@RestController
@RequestMapping("/api/fila/eventos/{eventoId}")
@RequiredArgsConstructor
public class FilaVirtualController {

    private final FilaVirtualService filaVirtual;
    private final CatalogoClient catalogoClient;

    @Operation(summary = "Entrar a la fila de un evento",
            description = "Solo CLIENTE. Si el evento no es de alta demanda responde NO_REQUIERE_FILA y se puede reservar directo. "
                    + "Si ya estaba en la fila conserva su lugar.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Estado del cliente en la fila"),
            @ApiResponse(responseCode = "409", description = "El evento no está a la venta"),
            @ApiResponse(responseCode = "503", description = "La fila virtual no está disponible")
    })
    @PostMapping
    public ResponseEntity<EstadoFilaDTO> entrar(@PathVariable Long eventoId, Authentication auth) {
        EventoCatalogoDTO evento = catalogoClient.obtenerEvento(eventoId);
        if (evento.getEstado() != null && !"PUBLICADO".equals(evento.getEstado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El evento no está disponible para la venta");
        }
        if (!Boolean.TRUE.equals(evento.getAltaDemanda())) {
            return ResponseEntity.ok(EstadoFilaDTO.sin(eventoId, EstadoFila.NO_REQUIERE_FILA));
        }
        return ResponseEntity.ok(filaVirtual.entrar(eventoId, auth.getName()));
    }

    @Operation(summary = "Ver mi lugar en la fila",
            description = "Solo CLIENTE. El front lo consulta cada pocos segundos hasta que el estado sea HABILITADO.")
    @GetMapping
    public ResponseEntity<EstadoFilaDTO> estado(@PathVariable Long eventoId, Authentication auth) {
        return ResponseEntity.ok(filaVirtual.estado(eventoId, auth.getName()));
    }

    @Operation(summary = "Salir de la fila", description = "Solo CLIENTE. Libera su lugar o su turno.")
    @DeleteMapping
    public ResponseEntity<Void> salir(@PathVariable Long eventoId, Authentication auth) {
        filaVirtual.salir(eventoId, auth.getName());
        return ResponseEntity.noContent().build();
    }
}
