# TicketYa - Plataforma de Venta de Entradas (TUDAI - UNICEN)

![Java](https://img.shields.io/badge/Java-17-orange) ![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F) ![PostgreSQL](https://img.shields.io/badge/PostgreSQL-H2-336791) ![MongoDB](https://img.shields.io/badge/MongoDB-NoSQL-47A248) ![Redis](https://img.shields.io/badge/Redis-fila%20virtual-DC382D) ![Docker](https://img.shields.io/badge/Docker-Compose-2496ED)

**Trabajo Práctico de Arquitectura Web (2026) - Entrega 2 (evolución del core)**

Backend de una plataforma de venta de entradas para eventos, construido con **microservicios en Java y Spring Boot**. Un API Gateway con autenticación JWT enruta a 4 servicios (catálogo, ventas, preferencias y notificaciones), cada uno con su propia base de datos. Todo el sistema se levanta con un solo `docker compose up --build`.

## Qué resuelve

- **Catálogo de eventos:** lugares, sectores y eventos, con búsqueda por filtros combinados (JPA Specifications).
- **Reservas y compras:** reserva temporal de 10 minutos y prevención de doble venta con bloqueo pesimista, probada con tests de concurrencia.
- **Pagos con resiliencia:** pasarela de pagos simulada con timeout, reintentos, circuit breaker y fallback (Resilience4j).
- **Fila virtual en Redis** para eventos de alta demanda.
- **Devoluciones, cancelación de eventos con reintegro, reportes para organizadores y control de acceso por QR.**
- **Preferencias y recomendaciones** de eventos guardadas en MongoDB.
- **Notificaciones** asíncronas (email y push simulados) por compra, cancelación, cambios y artista favorito.
- **Seguridad:** login con JWT, 4 roles (cliente, organizador, admin y personal de acceso) y credencial aparte para las llamadas internas entre servicios.

## Stack

| Área | Tecnologías |
|---|---|
| Lenguaje y framework | Java 17, Spring Boot 4, Spring Web MVC, Spring Cloud Gateway |
| Persistencia | Spring Data JPA, PostgreSQL (H2 en desarrollo), MongoDB, Redis |
| Seguridad | Spring Security, JWT (jjwt), BCrypt |
| Resiliencia | Resilience4j (circuit breaker, retry, time limiter) |
| Documentación | Swagger / OpenAPI (springdoc), colección de Postman |
| Tests | JUnit, Spring Boot Test, Testcontainers |
| Infraestructura | Docker, Docker Compose, Maven |

---

## Arquitectura del Sistema

El sistema está diseñado bajo una arquitectura de microservicios con Spring Boot, API Gateway y una base de datos por servicio: PostgreSQL (H2 en desarrollo local) para el gateway, catálogo, ventas y notificaciones, MongoDB (NoSQL) para preferencias y Redis para la fila virtual de los eventos de alta demanda. Todo se levanta con `docker compose up --build`.

```mermaid
graph TD
    Client["Cliente / Web / Postman"] -->|HTTP :8080| Gateway["API Gateway (puerto 8080)"]

    subgraph RedInterna ["Red Interna de Microservicios"]
        Gateway -->|"/api/eventos/**, /api/lugares/**"| CatService["catalogo-service (puerto 8081)"]
        Gateway -->|"/api/reservas/**, /api/compras/**, /api/devoluciones/**, /api/fila/**"| VenService["ventas-service (puerto 8082)"]
        Gateway -->|"/api/preferencias/**, /api/recomendaciones/**"| PrefService["preferencias-service (puerto 8083)"]
        CatService -.->|"POST /internal/eventos/{id}/cancelacion"| VenService
        VenService -.->|"POST /internal/compras (asíncrono)"| PrefService
        Gateway -->|"/api/notificaciones/**"| NotService["notificaciones-service (puerto 8084)"]
        VenService -.->|"avisos (asíncrono)"| NotService
        CatService -.->|"avisos (asíncrono)"| NotService
    end

    subgraph BasesDatos ["Una base por servicio (PostgreSQL y MongoDB en Docker)"]
        CatService --- DBCat["(db_catalogo)"]
        VenService --- DBVen["(db_ventas)"]
        PrefService --- DBPref["(db_preferencias - MongoDB)"]
        NotService --- DBNot["(db_notificaciones)"]
        VenService --- Redis["(fila virtual - Redis)"]
    end

    subgraph Externos ["Servicios Externos Simulados"]
        VenService -->|"Mock (timeout, reintentos, circuit breaker)"| Pasarela["pasarela de pagos Mock"]
    end
```

---

## Microservicios y Puertos

| Microservicio | Puerto | Responsabilidad Principal |
|---|---|---|
| **api-gateway** | `8080` | Punto de entrada único, ruteo y validación del JWT |
| **catalogo-service** | `8081` | Lugares, Sectores, Eventos y búsqueda multicriterio |
| **ventas-service** | `8082` | Reservas temporales (10 min), concurrencia, pagos, devoluciones, QR y fila virtual (Redis) |
| **preferencias-service** | `8083` | Preferencias de clientes y recomendaciones (MongoDB) |
| **notificaciones-service** | `8084` | Avisos por email y push (simulados): compra, cancelación, cambios y artista favorito |

---

## Instrucciones de Ejecución

### Opción A: todo el sistema con Docker (recomendado)

Requisito: Docker Desktop abierto. Desde la raíz del repositorio:

```powershell
docker compose up --build
```

La primera vez tarda unos minutos porque compila los 5 proyectos y baja las imágenes. Levanta 11 contenedores:
el gateway, los 4 microservicios, 4 PostgreSQL (gateway, catálogo, ventas y notificaciones), 1 MongoDB (preferencias)
y 1 Redis (fila virtual).
Cuando en el log aparece `Started ApiGatewayApplication`, el sistema está listo en **http://localhost:8080**
(Swagger: http://localhost:8080/swagger-ui.html). Solo el gateway publica un puerto.

```powershell
docker compose ps          # estado de los contenedores
docker compose logs -f ventas-service
docker compose down        # apagar (los datos quedan en los volúmenes)
docker compose down -v     # apagar y borrar los datos
```

### Opción B: cada servicio por separado (desarrollo)

Requisitos:
* Java 17 o superior.
* Git.
* Docker (para MongoDB y para las pruebas de preferencias-service).

En este modo catálogo, ventas y el gateway usan H2 en archivo (no hace falta PostgreSQL).

#### Levantar los servicios (en terminales separadas)

1. **Catalogo Service:**
```powershell
cd catalogo-service
.\mvnw spring-boot:run
```

2. **Ventas Service:**
```powershell
cd ventas-service
.\mvnw spring-boot:run
```

3. **MongoDB** (lo usa preferencias-service):
```powershell
docker run -d --name ticketya-mongo -p 27017:27017 mongo:7
```
Las veces siguientes alcanza con `docker start ticketya-mongo`.

4. **Preferencias Service:**
```powershell
cd preferencias-service
.\mvnw spring-boot:run
```

5. **Redis** (fila virtual de ventas, solo para eventos de alta demanda):
```powershell
docker run -d --name ticketya-redis -p 6379:6379 redis:7-alpine
```

6. **Notificaciones Service:**
```powershell
cd notificaciones-service
.\mvnw spring-boot:run
```

7. **API Gateway:**
```powershell
cd api-gateway
.\mvnw spring-boot:run
```

### Autenticación JWT

Los endpoints protegidos usan `Authorization: Bearer <token>`. En Postman, ejecutar primero
el request **Login** del rol que se va a probar; el script de respuesta guarda el JWT en la
variable `jwt`. Ejecutar nuevamente el login al cambiar de rol.

Ejemplo para obtener un token:
```powershell
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/auth/login" `
  -ContentType "application/json" `
  -Body '{"username":"cliente-1","password":"cliente123"}'
```

Usuarios de prueba:

| Usuario | Contraseña | Rol |
|---|---|---|
| `cliente-1` | `cliente123` | `CLIENTE` |
| `org-1` | `organizador123` | `ORGANIZADOR` |
| `admin-1` | `admin123` | `ADMIN` |
| `acceso-1` | `acceso123` | `PERSONAL_ACCESO` |

Usar el token devuelto en las solicitudes protegidas:

```text
Authorization: Bearer <token>
```

El gateway valida el JWT, reemplaza cualquier `X-User-Id` o `X-User-Role` enviado por el cliente y propaga los datos verificados al microservicio. También genera o conserva `X-Correlation-Id`.

Los valores de fallback incluidos en los archivos de configuración son solo para desarrollo
local y la entrega universitaria. En otro entorno pueden reemplazarse mediante `JWT_SECRET`.

Las llamadas internas entre microservicios usan una credencial separada:

```text
INTERNAL_SERVICE_SECRET=<misma clave secreta larga en catálogo y ventas>
JWT_SECRET=<misma clave de firma JWT en gateway, catálogo y ventas>
```

Ejemplo al iniciar los servicios en PowerShell:

```powershell
$env:JWT_SECRET="ticketya-jwt-clave-secreta-de-al-menos-32-caracteres"
$env:INTERNAL_SERVICE_SECRET="ticketya-interno-clave-secreta-de-al-menos-32-caracteres"
```

La colección Postman actualizada está en
[docs/TicketYa-Entrega1.postman_collection.json](docs/TicketYa-Entrega1.postman_collection.json).
Incluye login por rol y guarda el JWT automáticamente. No incluye el secreto de comunicación
interna.

---

## Documentación Técnica Adicional

Los diagramas detallados exigidos por la cátedra se encuentran en el directorio [docs/arquitectura.md](docs/arquitectura.md):
* **Diagrama de Secuencia:** Flujo completo de compra, reserva, rechazo y expiración por timeout.
* **Diagrama Entidad-Relación (DER):** Esquema relacional, referencias lógicas entre microservicios y datos solapados.
* **Features y User Stories:** [docs/user-stories.md](docs/user-stories.md), con criterios de aceptación.
* **Despliegue con Docker:** sección 9 de [docs/arquitectura.md](docs/arquitectura.md).
* **Resiliencia (timeouts, reintentos, circuit breaker y fallback), notificaciones y fila virtual:** secciones 10, 11 y 12 de [docs/arquitectura.md](docs/arquitectura.md).
* **Listado de Endpoints:** [docs/endpoints.md](docs/endpoints.md), con parámetros, códigos de respuesta y ejemplos.
* **Colección de Postman y Datos de Prueba (Seed Data):** [docs/TicketYa-Entrega1.postman_collection.json](docs/TicketYa-Entrega1.postman_collection.json) (importar en Postman; incluye login JWT, seed data, búsquedas, reservas, compras, devoluciones, reportes y control de acceso).

### Documentación OpenAPI (Swagger)
Con los servicios levantados, entrar a **http://localhost:8080/swagger-ui.html** y elegir el servicio (`catalogo-service`, `ventas-service`, `preferencias-service` o `notificaciones-service`) arriba a la derecha.

---

## Tests

Cada servicio tiene sus tests (JUnit y Spring Boot Test), entre ellos tests de concurrencia contra la doble venta, de la fila virtual con Redis y de la integración con notificaciones. Los que usan MongoDB o Redis levantan un contenedor con Testcontainers, así que necesitan Docker abierto (sin Docker, el test de Redis se saltea).

```powershell
cd ventas-service
.\mvnw test
```
