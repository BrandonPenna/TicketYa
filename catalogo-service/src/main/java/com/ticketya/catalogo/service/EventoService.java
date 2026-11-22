package com.ticketya.catalogo.service;

import com.ticketya.catalogo.client.VentasClient;
import com.ticketya.catalogo.dto.EventoCreateDTO;
import com.ticketya.catalogo.dto.EventoFiltroDTO;
import com.ticketya.catalogo.model.*;
import com.ticketya.catalogo.repository.EventoRepository;
import com.ticketya.catalogo.repository.LugarRepository;
import com.ticketya.catalogo.repository.SectorRepository;
import com.ticketya.catalogo.specification.EventoSpecification;
import com.ticketya.catalogo.event.EventoModificadoEvent;
import com.ticketya.catalogo.event.EventoPublicadoEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class EventoService {

    private final EventoRepository eventoRepository;
    private final LugarRepository lugarRepository;
    private final SectorRepository sectorRepository;
    private final VentasClient ventasClient;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public Evento crearEventoBorrador(EventoCreateDTO dto, String organizadorId) {
        Lugar lugar = lugarRepository.findById(dto.getLugarId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Lugar no encontrado con ID: " + dto.getLugarId()));

        Evento evento = Evento.builder()
                .nombre(dto.getNombre())
                .descripcion(dto.getDescripcion())
                .tipo(dto.getTipo())
                .organizadorId(organizadorId)
                .participantes(dto.getParticipantes())
                .fechaHora(dto.getFechaHora())
                .lugar(lugar)
                .estado(EstadoEvento.BORRADOR)
                .altaDemanda(Boolean.TRUE.equals(dto.getAltaDemanda()))
                .build();

        if (dto.getPrecios() != null) {
            for (var pDto : dto.getPrecios()) {
                Sector sector = sectorRepository.findById(pDto.getSectorId())
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Sector no encontrado con ID: " + pDto.getSectorId()));

                EventoPrecioSector eps = EventoPrecioSector.builder()
                        .evento(evento)
                        .sector(sector)
                        .precio(pDto.getPrecio())
                        .build();

                evento.getPreciosSectores().add(eps);
            }
        }

        evento.recalcularPrecioDesde();
        return eventoRepository.save(evento);
    }

    @Transactional
    public Evento publicarEvento(Long eventoId, String organizadorId) {
        Evento evento = buscarPorId(eventoId);

        if (!evento.getOrganizadorId().equals(organizadorId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo el organizador creador puede publicar este evento");
        }
        if (evento.getPreciosSectores().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede publicar un evento sin precios definidos por sector");
        }

        evento.setEstado(EstadoEvento.PUBLICADO);
        Evento publicado = eventoRepository.save(evento);
        // Req. 11: avisar a los fans de los participantes que viven en la ciudad del evento (después del commit)
        eventPublisher.publishEvent(new EventoPublicadoEvent(publicado.getId(), publicado.getNombre(),
                publicado.getLugar() != null ? publicado.getLugar().getCiudad() : null, publicado.getFechaHora(),
                java.util.List.copyOf(publicado.getParticipantes()), correlationId()));
        return publicado;
    }

    // Cancela el evento y pide a ventas el reintegro de las entradas
    @Transactional
    public Evento cancelarEvento(Long eventoId, String userId, String role) {
        Evento evento = buscarPorId(eventoId);

        if ("ORGANIZADOR".equalsIgnoreCase(role) && !evento.getOrganizadorId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Solo el organizador creador puede cancelar este evento");
        }
        if (evento.getEstado() == EstadoEvento.CANCELADO || evento.getEstado() == EstadoEvento.FINALIZADO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El evento ya está " + evento.getEstado());
        }

        if (evento.getEstado() != EstadoEvento.BORRADOR) {
            ventasClient.procesarCancelacion(eventoId);
        }

        evento.setEstado(EstadoEvento.CANCELADO);
        return eventoRepository.save(evento);
    }

    // Suspende un evento publicado o agotado (solo admin)
    @Transactional
    public Evento suspenderEvento(Long eventoId) {
        Evento evento = buscarPorId(eventoId);

        if (evento.getEstado() != EstadoEvento.PUBLICADO && evento.getEstado() != EstadoEvento.AGOTADO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solo se puede suspender un evento publicado o agotado");
        }

        evento.setEstado(EstadoEvento.SUSPENDIDO);
        Evento suspendido = eventoRepository.save(evento);
        avisarCambio(suspendido, "suspendido", "El evento \"" + suspendido.getNombre()
                + "\" fue suspendido temporalmente. Tus entradas siguen siendo válidas: te avisaremos cuando se reactive.");
        return suspendido;
    }

    // Vuelve a publicar un evento suspendido (solo admin)
    @Transactional
    public Evento reactivarEvento(Long eventoId) {
        Evento evento = buscarPorId(eventoId);

        if (evento.getEstado() != EstadoEvento.SUSPENDIDO) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solo se puede reactivar un evento suspendido");
        }

        evento.setEstado(EstadoEvento.PUBLICADO);
        Evento reactivado = eventoRepository.save(evento);
        avisarCambio(reactivado, "reactivado", "El evento \"" + reactivado.getNombre()
                + "\" volvió a estar activo para el " + reactivado.getFechaHora() + ". Tus entradas siguen siendo válidas.");
        return reactivado;
    }

    // Búsqueda con orden por fecha, precio o relevancia
    public Page<Evento> buscarEventos(EventoFiltroDTO filtro, String orden, Pageable pageable) {
        if ("relevancia".equalsIgnoreCase(orden)) {
            Pageable sinOrden = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
            return eventoRepository.findAll(
                    EventoSpecification.conFiltros(filtro)
                            .and(EventoSpecification.ordenadoPorRelevancia(filtro != null ? filtro.getQ() : null)),
                    sinOrden);
        }
        return eventoRepository.findAll(EventoSpecification.conFiltros(filtro), pageable);
    }

    public Evento buscarPorId(Long id) {
        return eventoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Evento no encontrado con ID: " + id));
    }

    // Req. 11 "cambio de un evento": notificaciones avisa a quienes tienen entradas (los consulta a ventas)
    private void avisarCambio(Evento evento, String cambio, String detalle) {
        eventPublisher.publishEvent(new EventoModificadoEvent(evento.getId(), evento.getNombre(), detalle,
                cambio + "-" + evento.getId() + "-" + System.currentTimeMillis(), correlationId()));
    }

    private static String correlationId() {
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sra) {
            return sra.getRequest().getHeader("X-Correlation-Id");
        }
        return null;
    }
}
