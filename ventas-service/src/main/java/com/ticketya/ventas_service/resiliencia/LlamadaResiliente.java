package com.ticketya.ventas_service.resiliencia;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import lombok.extern.slf4j.Slf4j;

import java.time.Duration;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/**
 * Envuelve las llamadas a un servicio externo con los tres mecanismos de Resilience4j, en este orden:
 *
 *   Retry( CircuitBreaker( TimeLimiter( llamada ) ) )
 *
 *  - TimeLimiter: si la llamada tarda más que el timeout, se corta y cuenta como falla.
 *  - CircuitBreaker: si en las últimas N llamadas fallan demasiadas, se "abre" y durante un tiempo rechaza
 *    al instante sin llamar al servicio (no esperamos timeouts contra algo que sabemos caído).
 *  - Retry: reintenta las fallas transitorias con espera creciente (backoff exponencial).
 *    No reintenta cuando el circuito está abierto.
 *
 * Si después de todo sigue fallando, lanza ServicioExternoNoDisponibleException y quien llama decide el fallback.
 */
@Slf4j
public class LlamadaResiliente {

    private final String nombre;
    private final CircuitBreaker circuitBreaker;
    private final Retry retry;
    private final TimeLimiter timeLimiter;
    private final ExecutorService executor;

    public LlamadaResiliente(String nombre, Configuracion config) {
        this.nombre = nombre;
        this.timeLimiter = TimeLimiter.of(nombre, TimeLimiterConfig.custom()
                .timeoutDuration(Duration.ofMillis(config.timeoutMs()))
                .cancelRunningFuture(true)
                .build());
        this.circuitBreaker = CircuitBreaker.of(nombre, CircuitBreakerConfig.custom()
                .slidingWindowSize(config.ventanaLlamadas())
                .minimumNumberOfCalls(config.minimoLlamadas())
                .failureRateThreshold(config.porcentajeFallasParaAbrir())
                .waitDurationInOpenState(Duration.ofMillis(config.abiertoMs()))
                .permittedNumberOfCallsInHalfOpenState(2)
                .recordExceptions(TimeoutException.class, ServicioExternoNoDisponibleException.class)
                .build());
        this.retry = Retry.of(nombre, RetryConfig.custom()
                .maxAttempts(config.intentos())
                .intervalFunction(IntervalFunction.ofExponentialBackoff(config.esperaInicialMs(), 2.0))
                .retryExceptions(TimeoutException.class, ServicioExternoNoDisponibleException.class)
                .ignoreExceptions(CallNotPermittedException.class)
                .build());
        this.executor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "externo-" + nombre);
            t.setDaemon(true);
            return t;
        });

        circuitBreaker.getEventPublisher().onStateTransition(e ->
                log.warn("[CIRCUIT_BREAKER] servicio={} {}", nombre, e.getStateTransition()));
        retry.getEventPublisher().onRetry(e ->
                log.warn("[REINTENTO] servicio={} intento={} causa={}", nombre, e.getNumberOfRetryAttempts(),
                        e.getLastThrowable() != null ? e.getLastThrowable().toString() : "-"));
    }

    public <T> T ejecutar(Supplier<T> llamada) {
        Callable<T> conTimeout = () -> {
            try {
                return timeLimiter.executeFutureSupplier(() -> CompletableFuture.supplyAsync(llamada, executor));
            } catch (ExecutionException | CompletionException e) {
                throw desenvolver(e);
            }
        };
        Callable<T> protegida = Retry.decorateCallable(retry, CircuitBreaker.decorateCallable(circuitBreaker, conTimeout));
        try {
            return protegida.call();
        } catch (CallNotPermittedException e) {
            throw new ServicioExternoNoDisponibleException(
                    "El servicio " + nombre + " está fuera de servicio (circuit breaker abierto)", e);
        } catch (TimeoutException e) {
            throw new ServicioExternoNoDisponibleException("El servicio " + nombre + " no respondió a tiempo", e);
        } catch (ServicioExternoNoDisponibleException e) {
            throw e;
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new ServicioExternoNoDisponibleException("Error llamando a " + nombre, e);
        }
    }

    public CircuitBreaker.State estado() {
        return circuitBreaker.getState();
    }

    private static Exception desenvolver(Exception e) {
        Throwable causa = e.getCause();
        return causa instanceof Exception ex ? ex : e;
    }

    /** Parámetros de resiliencia de un servicio externo. */
    public record Configuracion(long timeoutMs, int intentos, long esperaInicialMs, int ventanaLlamadas,
                                int minimoLlamadas, float porcentajeFallasParaAbrir, long abiertoMs) {
    }
}
