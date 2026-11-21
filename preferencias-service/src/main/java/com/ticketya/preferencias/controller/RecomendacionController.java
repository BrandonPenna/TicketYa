package com.ticketya.preferencias.controller;

import com.ticketya.preferencias.dto.EventoRecomendadoDTO;
import com.ticketya.preferencias.service.RecomendacionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Recomendaciones", description = "Eventos sugeridos según preferencias e historial de compras (Req. 10)")
@RestController
@RequestMapping("/api/recomendaciones")
@RequiredArgsConstructor
public class RecomendacionController {

    private static final int MAXIMO = 50;

    private final RecomendacionService recomendacionService;

    @Operation(summary = "Ver eventos recomendados para mí",
            description = "Solo CLIENTE. Combina lo que compraron otros clientes con mis mismos eventos y mis preferencias. "
                    + "Cada evento trae un puntaje y los motivos de la recomendación.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Eventos ordenados de más a menos recomendado")})
    @GetMapping
    public ResponseEntity<List<EventoRecomendadoDTO>> recomendar(
            @Parameter(description = "Cantidad máxima de eventos (1 a 50)") @RequestParam(defaultValue = "10") int limite,
            Authentication authentication) {
        return ResponseEntity.ok(recomendacionService.recomendarParaCliente(
                authentication.getName(), acotar(limite)));
    }

    @Operation(summary = "Quienes compraron este evento también compraron...",
            description = "Público. Devuelve otros eventos vigentes que compraron los clientes de este evento.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Eventos relacionados")})
    @GetMapping("/eventos/{eventoId}")
    public ResponseEntity<List<EventoRecomendadoDTO>> tambienCompraron(
            @PathVariable Long eventoId,
            @RequestParam(defaultValue = "5") int limite) {
        return ResponseEntity.ok(recomendacionService.tambienCompraron(eventoId, acotar(limite)));
    }

    private static int acotar(int limite) {
        return Math.max(1, Math.min(limite, MAXIMO));
    }
}
