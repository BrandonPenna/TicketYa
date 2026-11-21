# Tasks: Preferencias y Recomendaciones (Entrega 2)

## 1. Microservicio
- [x] 1.1 Crear `preferencias-service` con Spring Boot y MongoDB (`db_preferencias`).
- [x] 1.2 Documentos `Preferencia` e `HistorialCompra` con índices.
- [x] 1.3 Seguridad JWT (solo CLIENTE) y credencial interna para `/internal/**`.

## 2. Funcionalidad
- [x] 2.1 `GET/PUT /api/preferencias`.
- [x] 2.2 `GET /api/recomendaciones` con puntaje y motivos.
- [x] 2.3 `GET /api/recomendaciones/eventos/{id}` (también compraron).
- [x] 2.4 `POST /internal/compras` idempotente y `GET /internal/preferencias/interesados`.

## 3. Integración
- [x] 3.1 ventas avisa compras confirmadas en forma asíncrona después del commit.
- [x] 3.2 Rutas y Swagger en el gateway, con control de rol.

## 4. Pruebas y documentación
- [x] 4.1 Pruebas con MongoDB real (Testcontainers) y de seguridad por rol.
- [x] 4.2 DER, justificación de MongoDB, endpoints, README y Postman.
- [ ] 4.3 Agregar el servicio y MongoDB al docker-compose (cambio de despliegue).
