package com.ticketya.notificaciones.service;

import com.ticketya.notificaciones.client.ServiciosInternosClient;
import com.ticketya.notificaciones.dto.EventoModificadoDTO;
import com.ticketya.notificaciones.dto.EventoPublicadoDTO;
import com.ticketya.notificaciones.dto.NotificacionRequestDTO;
import com.ticketya.notificaciones.model.Notificacion;
import com.ticketya.notificaciones.model.TipoNotificacion;
import com.ticketya.notificaciones.repository.NotificacionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificacionService {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final NotificacionRepository notificacionRepository;
    private final EnvioSimuladoService envio;
    private final ServiciosInternosClient serviciosInternos;

    @Value("${ticketya.notificaciones.porcentaje-fallas:0}")
    private int porcentajeFallas;

    /** Envía el mismo aviso a cada destinatario. Devuelve cuántas notificaciones nuevas se enviaron. */
    public int notificar(NotificacionRequestDTO dto) {
        simularFalla();
        return enviarA(dto.getDestinatarios(), dto.getTipo(), dto.getTitulo(), dto.getMensaje(),
                dto.getEventoId(), dto.getClaveIdempotencia());
    }

    /** Req. 11: "cuando un artista favorito de un cliente publica un evento en su ciudad". */
    public int eventoPublicado(EventoPublicadoDTO dto) {
        simularFalla();
        Set<String> interesados = new LinkedHashSet<>();
        for (String artista : dto.getParticipantes()) {
            interesados.addAll(serviciosInternos.clientesInteresadosEnArtista(artista, dto.getCiudad()));
        }
        String cuando = dto.getFechaHora() != null ? " el " + dto.getFechaHora().format(FECHA) : "";
        return enviarA(interesados, TipoNotificacion.ARTISTA_FAVORITO,
                "Nuevo evento en " + dto.getCiudad(),
                String.join(", ", dto.getParticipantes()) + " se presenta en " + dto.getCiudad() + cuando
                        + ": \"" + dto.getNombre() + "\". ¡Ya podés comprar tus entradas!",
                dto.getEventoId(), "publicado-" + dto.getEventoId());
    }

    /** Req. 11: "ante la cancelación o cambio de un evento" (el cambio; la cancelación la avisa ventas). */
    public int eventoModificado(EventoModificadoDTO dto) {
        simularFalla();
        List<String> compradores = serviciosInternos.compradoresDelEvento(dto.getEventoId());
        return enviarA(compradores, TipoNotificacion.EVENTO_MODIFICADO,
                "Cambio en " + dto.getNombre(), dto.getDetalle(), dto.getEventoId(), dto.getClaveIdempotencia());
    }

    public List<Notificacion> deUsuario(String usuarioId) {
        return notificacionRepository.findByDestinatarioIdOrderByFechaEnvioDescIdDesc(usuarioId);
    }

    private int enviarA(Collection<String> destinatarios, TipoNotificacion tipo, String titulo, String mensaje,
                        Long eventoId, String clave) {
        int nuevas = 0;
        for (String destinatario : new LinkedHashSet<>(destinatarios)) {
            String claveDestinatario = clave + ":" + destinatario;
            if (notificacionRepository.existsByClaveIdempotencia(claveDestinatario)) {
                continue; // reintento de un aviso que ya se mandó
            }
            Notificacion n = Notificacion.builder()
                    .destinatarioId(destinatario)
                    .tipo(tipo)
                    .titulo(titulo)
                    .mensaje(mensaje)
                    .eventoId(eventoId)
                    .claveIdempotencia(claveDestinatario)
                    .fechaEnvio(LocalDateTime.now())
                    .build();
            try {
                notificacionRepository.saveAndFlush(n);
            } catch (DataIntegrityViolationException duplicada) {
                continue; // dos reintentos simultáneos: el UNIQUE deja pasar uno solo
            }
            envio.enviar(n);
            nuevas++;
        }
        log.info("[NOTIFICACIONES] tipo={} clave={} destinatarios={} nuevas={}", tipo, clave, destinatarios.size(), nuevas);
        return nuevas;
    }

    // Permite simular un servicio de notificaciones inestable para demostrar la resiliencia de quien llama
    private void simularFalla() {
        if (porcentajeFallas > 0 && ThreadLocalRandom.current().nextInt(100) < porcentajeFallas) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Falla simulada del servicio de notificaciones");
        }
    }
}
