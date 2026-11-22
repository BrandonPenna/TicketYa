# Tasks: Resiliencia, Notificaciones y Fila Virtual (Entrega 2)

- [x] 1. `LlamadaResiliente` (Resilience4j: timeout, circuit breaker y reintentos) y `PasarelaPagosClient` con claves de idempotencia.
- [x] 2. Fallback de pago: 503 y la reserva sigue vigente; reintegros con clave propia.
- [x] 3. `notificaciones-service`: modelo, idempotencia por destinatario, `GET /api/notificaciones` y endpoints internos.
- [x] 4. Ventas: avisos de compra confirmada y evento cancelado (asíncronos, después del commit) con tabla de pendientes y reenvío programado.
- [x] 5. Catálogo: avisos al publicar (artista favorito en la ciudad) y al suspender o reactivar (compradores).
- [x] 6. Fila virtual en Redis: entrar, estado, salir, tandas programadas, turnos que vencen y control en la reserva.
- [x] 7. Gateway: rutas de notificaciones y fila, timeouts hacia los servicios y 503 si uno está caído.
- [x] 8. Docker compose con `db-notificaciones`, `notificaciones-service` y `redis`.
- [x] 9. Tests: resiliencia (pasarela, notificaciones, listener), notificaciones-service, fila con Redis real (Testcontainers).
- [x] 10. Documentar en arquitectura.md (secciones 10, 11 y 12), endpoints.md, README y Postman.
