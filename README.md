# TicketYa - Plataforma de Venta de Entradas (TUDAI - UNICEN)

**Trabajo Práctico de Arquitectura Web (2026) - Entrega 2 (evolución del core)**

---

## Arquitectura del Sistema

El sistema está diseñado bajo una arquitectura de microservicios con Spring Boot, API Gateway y una base de datos por servicio: PostgreSQL (H2 en desarrollo local) para el gateway, catálogo y ventas, y MongoDB (NoSQL) para preferencias. Todo se levanta con `docker compose up --build`.

```mermaid
graph TD
    Client["Cliente / Web / Postman"] -->|HTTP :8080| Gateway["API Gateway (puerto 8080)"]

    subgraph RedInterna ["Red Interna de Microservicios"]
        Gateway -->|"/api/eventos/**, /api/lugares/**"| CatService["catalogo-service (puerto 8081)"]
        Gateway -->|"/api/reservas/**, /api/compras/**, /api/devoluciones/**"| VenService["ventas-service (puerto 8082)"]
        Gateway -->|"/api/preferencias/**, /api/recomendaciones/**"| PrefService["preferencias-service (puerto 8083)"]
        CatService -.->|"POST /internal/eventos/{id}/cancelacion"| VenService
        VenService -.->|"POST /internal/compras (asíncrono)"| PrefService
    end

    subgraph BasesDatos ["Una base por servicio (PostgreSQL y MongoDB en Docker)"]
        CatService --- DBCat["(db_catalogo)"]
        VenService --- DBVen["(db_ventas)"]
        PrefService --- DBPref["(db_preferencias - MongoDB)"]
    end

    subgraph Externos ["Servicios Externos Simulados"]
        VenService -->|Mock| Pasarela["pasarela de pagos Mock"]
    end
```

---

## Microservicios y Puertos

| Microservicio | Puerto | Responsabilidad Principal |
|---|---|---|
| **api-gateway** | `8080` | Punto de entrada único, ruteo y validación del JWT |
| **catalogo-service** | `8081` | Lugares, Sectores, Eventos y búsqueda multicriterio |
| **ventas-service** | `8082` | Reservas temporales (10 min), concurrencia, pagos, devoluciones y QR |
| **preferencias-service** | `8083` | Preferencias de clientes y recomendaciones (MongoDB) |

---

## Instrucciones de Ejecución

### Opción A: todo el sistema con Docker (recomendado)

Requisito: Docker Desktop abierto. Desde la raíz del repositorio:

```powershell
docker compose up --build
```

La primera vez tarda unos minutos porque compila los 4 proyectos y baja las imágenes. Levanta 8 contenedores:
el gateway, los 3 microservicios, 3 PostgreSQL (gateway, catálogo y ventas) y 1 MongoDB (preferencias).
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

5. **API Gateway:**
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
* **Listado de Endpoints:** [docs/endpoints.md](docs/endpoints.md), con parámetros, códigos de respuesta y ejemplos.
* **Colección de Postman y Datos de Prueba (Seed Data):** [docs/TicketYa-Entrega1.postman_collection.json](docs/TicketYa-Entrega1.postman_collection.json) (importar en Postman; incluye login JWT, seed data, búsquedas, reservas, compras, devoluciones, reportes y control de acceso).

### Documentación OpenAPI (Swagger)
Con los servicios levantados, entrar a **http://localhost:8080/swagger-ui.html** y elegir `catalogo-service` o `ventas-service` arriba a la derecha.
