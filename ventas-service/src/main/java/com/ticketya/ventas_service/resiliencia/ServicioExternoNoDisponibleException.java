package com.ticketya.ventas_service.resiliencia;

/**
 * Un servicio externo (pasarela de pagos, notificaciones) no respondió: estaba caído, tardó más que el timeout
 * o el circuit breaker está abierto. No es un rechazo del pago: el resultado es desconocido.
 */
public class ServicioExternoNoDisponibleException extends RuntimeException {

    public ServicioExternoNoDisponibleException(String mensaje) {
        super(mensaje);
    }

    public ServicioExternoNoDisponibleException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
