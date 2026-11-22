package com.ticketya.ventas_service.fila;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Set;

/**
 * Fila virtual para eventos de alta demanda (Req. 6), guardada en Redis.
 *
 * Por qué Redis: la fila la comparten todas las instancias de ventas-service (si se escala horizontalmente,
 * todos ven la misma fila), las operaciones que usamos son atómicas y muy rápidas, y los turnos vencen solos.
 *
 * Claves por evento:
 *   fila:{eventoId}:espera  ZSET  clienteId -> número de llegada (orden FIFO)
 *   fila:{eventoId}:turnos  ZSET  clienteId -> instante en que vence su turno (habilitados para reservar)
 *   fila:{eventoId}:seq     contador de llegadas
 *   fila:activas            SET   eventos que tienen gente en la fila
 *
 * Cada intervaloMs se deja pasar una tanda: se sacan los primeros de "espera" (ZPOPMIN, atómico: dos instancias
 * nunca habilitan al mismo cliente) y se los pasa a "turnos" con vencimiento. Nunca hay más de maxHabilitados
 * con turno a la vez: así la base de ventas recibe una carga acotada aunque haya miles esperando.
 */
@Slf4j
@Service
public class FilaVirtualService {

    static final String ACTIVAS = "fila:activas";

    private final StringRedisTemplate redis;
    private final int tanda;
    private final long intervaloMs;
    private final long turnoMs;
    private final int maxHabilitados;

    public FilaVirtualService(StringRedisTemplate redis,
                              @Value("${ticketya.fila.tanda:50}") int tanda,
                              @Value("${ticketya.fila.intervalo-ms:5000}") long intervaloMs,
                              @Value("${ticketya.fila.turno-minutos:10}") long turnoMinutos,
                              @Value("${ticketya.fila.max-habilitados:200}") int maxHabilitados) {
        this.redis = redis;
        this.tanda = tanda;
        this.intervaloMs = intervaloMs;
        this.turnoMs = Duration.ofMinutes(turnoMinutos).toMillis();
        this.maxHabilitados = maxHabilitados;
    }

    /** Entra a la fila (si ya estaba, conserva su lugar) y devuelve su estado. */
    public EstadoFilaDTO entrar(Long eventoId, String clienteId) {
        return conRedis(() -> {
            if (turnoVigente(eventoId, clienteId) == null) {
                Double yaEsta = redis.opsForZSet().score(espera(eventoId), clienteId);
                if (yaEsta == null) {
                    Long llegada = redis.opsForValue().increment(seq(eventoId));
                    redis.opsForZSet().addIfAbsent(espera(eventoId), clienteId, llegada);
                    redis.opsForSet().add(ACTIVAS, eventoId.toString());
                    log.info("[FILA] eventoId={} clienteId={} entró a la fila", eventoId, clienteId);
                }
            }
            return estadoSinChequeo(eventoId, clienteId);
        });
    }

    public EstadoFilaDTO estado(Long eventoId, String clienteId) {
        return conRedis(() -> estadoSinChequeo(eventoId, clienteId));
    }

    public void salir(Long eventoId, String clienteId) {
        conRedis(() -> {
            redis.opsForZSet().remove(espera(eventoId), clienteId);
            redis.opsForZSet().remove(turnos(eventoId), clienteId);
            return null;
        });
    }

    /** Lo usa VentasServices antes de reservar un evento de alta demanda. */
    public boolean estaHabilitado(Long eventoId, String clienteId) {
        return conRedis(() -> turnoVigente(eventoId, clienteId) != null);
    }

    /** Al confirmar la compra el cliente deja su lugar libre para el siguiente. Si Redis falla no importa: el turno vence solo. */
    public void liberarTurno(Long eventoId, String clienteId) {
        try {
            redis.opsForZSet().remove(turnos(eventoId), clienteId);
        } catch (DataAccessException e) {
            log.warn("[FILA] No se pudo liberar el turno de {} en el evento {}: {}", clienteId, eventoId, e.getMessage());
        }
    }

    @Scheduled(fixedDelayString = "${ticketya.fila.intervalo-ms:5000}", initialDelayString = "${ticketya.fila.intervalo-ms:5000}")
    public void avanzarFilas() {
        try {
            Set<String> activas = redis.opsForSet().members(ACTIVAS);
            if (activas == null) {
                return;
            }
            for (String evento : activas) {
                avanzar(Long.valueOf(evento));
            }
        } catch (DataAccessException e) {
            log.warn("[FILA] Redis no disponible, la fila no avanzó en este ciclo: {}", e.getMessage());
        }
    }

    /** Deja pasar la próxima tanda de un evento. Es público para poder probarlo sin esperar al scheduler. */
    public int avanzar(Long eventoId) {
        long ahora = System.currentTimeMillis();
        ZSetOperations<String, String> zset = redis.opsForZSet();
        zset.removeRangeByScore(turnos(eventoId), 0, ahora); // turnos vencidos: liberan su lugar

        Long conTurno = zset.zCard(turnos(eventoId));
        long libres = maxHabilitados - (conTurno != null ? conTurno : 0);
        int pasan = (int) Math.max(0, Math.min(tanda, libres));
        int habilitados = 0;
        if (pasan > 0) {
            Set<ZSetOperations.TypedTuple<String>> siguientes = zset.popMin(espera(eventoId), pasan);
            if (siguientes != null) {
                for (ZSetOperations.TypedTuple<String> t : siguientes) {
                    zset.add(turnos(eventoId), t.getValue(), ahora + turnoMs);
                    habilitados++;
                }
            }
        }
        Long esperando = zset.zCard(espera(eventoId));
        if ((esperando == null || esperando == 0) && (conTurno == null || conTurno == 0) && habilitados == 0) {
            redis.opsForSet().remove(ACTIVAS, eventoId.toString());
        }
        if (habilitados > 0) {
            log.info("[FILA] eventoId={} habilitados={} siguenEsperando={}", eventoId, habilitados, esperando);
        }
        return habilitados;
    }

    private EstadoFilaDTO estadoSinChequeo(Long eventoId, String clienteId) {
        Double vence = turnoVigente(eventoId, clienteId);
        if (vence != null) {
            return new EstadoFilaDTO(eventoId, EstadoFila.HABILITADO, null, null, null,
                    LocalDateTime.ofInstant(Instant.ofEpochMilli(vence.longValue()), ZoneId.systemDefault()));
        }
        Long lugar = redis.opsForZSet().rank(espera(eventoId), clienteId);
        if (lugar == null) {
            return EstadoFilaDTO.sin(eventoId, EstadoFila.FUERA_DE_FILA);
        }
        long posicion = lugar + 1;
        long tandasHastaPasar = (posicion + tanda - 1) / tanda;
        return new EstadoFilaDTO(eventoId, EstadoFila.EN_ESPERA, posicion, redis.opsForZSet().zCard(espera(eventoId)),
                tandasHastaPasar * intervaloMs / 1000, null);
    }

    private Double turnoVigente(Long eventoId, String clienteId) {
        Double vence = redis.opsForZSet().score(turnos(eventoId), clienteId);
        return vence != null && vence > System.currentTimeMillis() ? vence : null;
    }

    // Si Redis no responde, la fila no puede garantizar el orden: se rechaza con 503 en lugar de dejar pasar a todos.
    private <T> T conRedis(java.util.function.Supplier<T> operacion) {
        try {
            return operacion.get();
        } catch (DataAccessException e) {
            log.warn("[FILA] Redis no disponible: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "La fila virtual no está disponible en este momento. Probá de nuevo en unos segundos.");
        }
    }

    private static String espera(Long eventoId) {
        return "fila:" + eventoId + ":espera";
    }

    private static String turnos(Long eventoId) {
        return "fila:" + eventoId + ":turnos";
    }

    private static String seq(Long eventoId) {
        return "fila:" + eventoId + ":seq";
    }
}
