package com.ticketya.preferencias.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Lo envía ventas-service cuando se confirma una compra. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompraRegistradaDTO {

    @NotBlank
    private String clienteId;

    @NotNull
    private Long eventoId;

    private LocalDateTime fechaCompra;
}
