package com.ticketya.preferencias.controller;

import com.ticketya.preferencias.dto.PreferenciaDTO;
import com.ticketya.preferencias.service.PreferenciaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Preferencias", description = "Tipos de evento, artistas favoritos y ciudad del cliente (Req. 10)")
@RestController
@RequestMapping("/api/preferencias")
@RequiredArgsConstructor
public class PreferenciaController {

    private final PreferenciaService preferenciaService;

    @Operation(summary = "Ver mis preferencias",
            description = "Solo CLIENTE. El cliente se toma del JWT. Si nunca guardó nada devuelve listas vacías.")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Preferencias del cliente")})
    @GetMapping
    public ResponseEntity<PreferenciaDTO> obtener(Authentication authentication) {
        return ResponseEntity.ok(preferenciaService.obtener(authentication.getName()));
    }

    @Operation(summary = "Guardar mis preferencias",
            description = "Solo CLIENTE. Reemplaza las preferencias anteriores. Tipos válidos: RECITAL, TEATRO, DEPORTE, CONFERENCIA, FESTIVAL, OTRO.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Preferencias guardadas"),
            @ApiResponse(responseCode = "400", description = "Tipo de evento inválido o datos mal formados")
    })
    @PutMapping
    public ResponseEntity<PreferenciaDTO> guardar(@Valid @RequestBody PreferenciaDTO dto,
                                                  Authentication authentication) {
        return ResponseEntity.ok(preferenciaService.guardar(authentication.getName(), dto));
    }
}
