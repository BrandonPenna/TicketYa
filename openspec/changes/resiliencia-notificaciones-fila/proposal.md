# Propuesta: Resiliencia, Notificaciones y Fila Virtual (Entrega 2)

## 1. Contexto
La Entrega 2 pide:
- Req. 6: fila virtual para eventos de alta demanda.
- Req. 11: notificaciones por email y push al confirmar una compra, al cancelar o cambiar un evento y cuando un artista favorito de un cliente publica un evento en su ciudad.
- Manejo de fallas de servicios externos: reintentos, timeouts y fallback para la pasarela de pagos y las notificaciones.

## 2. Alcance
- Resilience4j (timeout + circuit breaker + reintentos con backoff) en las llamadas a la pasarela y a notificaciones. Claves de idempotencia para que reintentar no cobre ni avise dos veces.
- Fallbacks: 503 con la reserva vigente si la pasarela no responde; avisos pendientes que se reenvían solos si notificaciones no responde; 503 claro desde el gateway si un microservicio está caído.
- Nuevo microservicio `notificaciones-service` (PostgreSQL propio), alimentado de forma asíncrona por ventas y catálogo.
- Fila virtual en Redis dentro de `ventas-service`, por tandas y con tope de clientes habilitados a la vez.
- Campo `altaDemanda` en el evento de catálogo.

## 3. Fuera de alcance
- Envío real de emails y push (se simulan con logs).
- Broker de mensajes (RabbitMQ/Kafka): la comunicación asíncrona es REST después del commit + reintentos + tabla de pendientes.
- WebSocket para la fila (el cliente consulta por polling) y rate limiting en el gateway.
