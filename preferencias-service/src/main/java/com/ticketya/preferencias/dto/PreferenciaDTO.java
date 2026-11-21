package com.ticketya.preferencias.dto;

import com.ticketya.preferencias.model.TipoEvento;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PreferenciaDTO {

    @Schema(description = "Tipos de evento que le interesan al cliente", example = "[\"RECITAL\", \"FESTIVAL\"]")
    @Builder.Default
    private List<TipoEvento> tiposEvento = new ArrayList<>();

    @Schema(description = "Artistas, equipos o disertantes favoritos (tal como figuran en el evento)",
            example = "[\"Banda A\"]")
    @Size(max = 50, message = "Se pueden guardar hasta 50 favoritos")
    @Builder.Default
    private List<String> artistasFavoritos = new ArrayList<>();

    @Schema(description = "Ciudad del cliente", example = "Tandil")
    @Size(max = 100)
    private String ciudad;

    @Schema(description = "Última modificación (solo lectura)", accessMode = Schema.AccessMode.READ_ONLY)
    private LocalDateTime actualizadoEn;
}
