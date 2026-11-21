package com.ticketya.preferencias.controller;

import com.ticketya.preferencias.dto.CompraRegistradaDTO;
import com.ticketya.preferencias.service.PreferenciaService;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * Endpoints que solo usan otros microservicios (requieren el header X-Internal-Token).
 * El gateway no los expone.
 */
@Hidden
@RestController
@RequestMapping("/internal")
@RequiredArgsConstructor
public class InternoController {

    private final PreferenciaService preferenciaService;

    /** ventas-service avisa una compra confirmada. 201 si es nueva, 200 si ya estaba registrada. */
    @PostMapping("/compras")
    public ResponseEntity<Map<String, Object>> registrarCompra(@Valid @RequestBody CompraRegistradaDTO dto) {
        boolean nueva = preferenciaService.registrarCompra(dto);
        return ResponseEntity.status(nueva ? HttpStatus.CREATED : HttpStatus.OK)
                .body(Map.of("registrada", nueva));
    }

    /** Clientes con ese artista favorito (y esa ciudad, si se indica). Para notificaciones. */
    @GetMapping("/preferencias/interesados")
    public ResponseEntity<List<String>> interesados(@RequestParam String artista,
                                                    @RequestParam(required = false) String ciudad) {
        return ResponseEntity.ok(preferenciaService.interesadosEnArtista(artista, ciudad));
    }
}
