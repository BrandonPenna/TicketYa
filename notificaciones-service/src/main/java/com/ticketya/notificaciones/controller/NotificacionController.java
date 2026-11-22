package com.ticketya.notificaciones.controller;

import com.ticketya.notificaciones.model.Notificacion;
import com.ticketya.notificaciones.service.NotificacionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Notificaciones", description = "Avisos enviados por email y push (Req. 11)")
@RestController
@RequestMapping("/api/notificaciones")
@RequiredArgsConstructor
public class NotificacionController {

    private final NotificacionService notificacionService;

    @Operation(summary = "Ver mis notificaciones",
            description = "Cualquier usuario autenticado. Devuelve solo las propias (el usuario sale del JWT), de la más nueva a la más vieja.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Notificaciones del usuario")})
    @GetMapping
    public ResponseEntity<List<Notificacion>> mias(Authentication authentication) {
        return ResponseEntity.ok(notificacionService.deUsuario(authentication.getName()));
    }
}
