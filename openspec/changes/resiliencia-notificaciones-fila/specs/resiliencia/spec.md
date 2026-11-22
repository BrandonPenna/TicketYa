# Spec Delta

## ADDED Requirements

### Requirement: Pasarela de pagos con timeout, reintentos y circuit breaker
Las llamadas a la pasarela SHALL cortarse por timeout, reintentarse ante fallas transitorias y dejar de intentarse mientras el circuito esté abierto.

#### Scenario: Pasarela caída al confirmar la compra
- **WHEN** la pasarela no responde después de los reintentos
- **THEN** el sistema MUST responder 503 y la reserva MUST seguir PENDIENTE hasta su vencimiento

#### Scenario: Reintento sin doble cobro
- **WHEN** un intento de pago se reintenta con la misma clave de idempotencia
- **THEN** la pasarela MUST devolver la misma transacción y no cobrar de nuevo

### Requirement: Las notificaciones no afectan la operación principal
Una falla de notificaciones-service SHALL NOT deshacer ni demorar una compra o una cancelación.

#### Scenario: Notificaciones caído
- **WHEN** un cliente confirma una compra con notificaciones-service caído
- **THEN** la compra MUST confirmarse y el aviso MUST quedar pendiente y reenviarse cuando el servicio vuelva
