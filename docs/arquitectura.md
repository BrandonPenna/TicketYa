# TicketYa - Documentación de Diseño y Arquitectura (Entrega 2)

## 1. Diagrama de Módulos de la Arquitectura de Solución

```mermaid
graph TD
    Client(["Cliente / Web / Postman"]) -->|"HTTP + JWT"| Gateway["API Gateway<br/>(puerto 8080)"]

    subgraph RedInterna ["Red Interna de Microservicios"]
        Gateway -->|"/api/eventos/**<br/>/api/lugares/**"| CatService["catalogo-service<br/>(puerto 8081)"]
        Gateway -->|"/api/reservas/**<br/>/api/compras/**<br/>/api/devoluciones/**<br/>/api/accesos/**<br/>/api/reportes/**<br/>/api/fila/**"| VenService["ventas-service<br/>(puerto 8082)"]
        Gateway -->|"/api/preferencias/**<br/>/api/recomendaciones/**"| PrefService["preferencias-service<br/>(puerto 8083)"]
        CatService -.->|"POST /internal/eventos/{id}/cancelacion<br/>X-Internal-Token"| VenService
        VenService -.->|"POST /internal/compras (asíncrono)<br/>X-Internal-Token"| PrefService
        PrefService -->|"GET /api/eventos"| CatService
        Gateway -->|"/api/notificaciones/**"| NotService["notificaciones-service<br/>(puerto 8084)"]
        VenService -.->|"POST /internal/notificaciones (asíncrono)"| NotService
        CatService -.->|"POST /internal/eventos-publicados<br/>/internal/eventos-modificados (asíncrono)"| NotService
        NotService -->|"GET /internal/preferencias/interesados"| PrefService
        NotService -->|"GET /internal/eventos/{id}/compradores"| VenService
    end

    subgraph BasesDatos ["Persistencia: una base por microservicio, cada una en su contenedor"]
        Gateway --- DBGw["(db_gateway<br/>PostgreSQL)"]
        CatService --- DBCat["(db_catalogo<br/>PostgreSQL)"]
        VenService --- DBVen["(db_ventas<br/>PostgreSQL)"]
        PrefService --- DBPref["(db_preferencias<br/>MongoDB)"]
        NotService --- DBNot["(db_notificaciones<br/>PostgreSQL)"]
        VenService --- Redis["(Fila virtual<br/>Redis)"]
    end

    subgraph Externos ["Servicios Externos Simulados"]
        VenService -->|"Mock con timeout, reintentos<br/>y circuit breaker"| Pasarela["Pasarela de Pagos"]
        NotService -->|"Simulado (log)"| Email["Email / Push"]
    end
```

### 1.1 Autenticación y confianza entre servicios

- `POST /api/auth/login` y `POST /api/auth/register` son atendidos por el Gateway.
- El login emite un JWT firmado con `JWT_SECRET`; usuarios y hashes BCrypt se guardan en la base H2 del Gateway.
- El Gateway valida el token, deriva de él el usuario y el rol, y propaga la identidad verificada. Los headers de identidad que pudiera enviar el cliente no son fuente de autenticación.
- `catalogo-service`, `ventas-service` y `preferencias-service` validan el JWT recibido con el mismo `JWT_SECRET`.
- Los servicios usan los claims del token para autorización y ownership. Las búsquedas públicas `GET` de eventos y lugares no requieren token.
- La cancelación interna de catálogo a ventas requiere además `X-Internal-Token`, configurado mediante `INTERNAL_SERVICE_SECRET`. Esa credencial no se incluye en Postman.
- Para ejecutar localmente, Gateway, catálogo y ventas comparten `JWT_SECRET`; catálogo y ventas comparten `INTERNAL_SERVICE_SECRET`.

Los valores de fallback de las configuraciones son para desarrollo local. Se pueden reemplazar
por variables de entorno al iniciar los procesos.

---

## 2. Diagrama de Secuencia: Flujo de Compra de Entrada Numerada

```mermaid
sequenceDiagram
    autonumber
    actor Cliente
    participant Gateway as API Gateway :8080
    participant Ventas as Ventas Service :8082
    participant DB as DB Ventas H2
    participant Pagos as Pasarela de Pagos Mock

    Cliente->>Gateway: POST /api/reservas
    Gateway->>Ventas: POST /api/reservas
    
    activate Ventas
    Note over Ventas,DB: clave_asiento UNIQUE (ver sección 4)
    Ventas->>DB: INSERT entrada con clave_asiento
    
    alt Asiento ocupado
        Ventas-->>Cliente: 409 Conflict
    else Asiento libre
        Ventas->>DB: Crear Reserva PENDIENTE (vence: 10 min)
        Ventas-->>Cliente: 201 Created (reservaId, expiraEn: 10 min)
    end
    deactivate Ventas

    alt Flujo A: El cliente paga a tiempo
        Cliente->>Gateway: POST /api/compras/confirmar (reservaId, datosPago)
        Gateway->>Ventas: Confirmar compra
        activate Ventas
        Ventas->>Pagos: Procesar cargo
        alt Pago Aprobado
            Pagos-->>Ventas: OK
            Ventas->>DB: Marcar Entrada VENDIDA + Generar Hash/QR unico
            Ventas-->>Cliente: 200 OK (Entrada con QR)
        else Pago Rechazado
            Pagos-->>Ventas: Error de cobro
            Ventas->>DB: Liberar Asiento (Reserva CANCELADA)
            Ventas-->>Cliente: 402 Payment Required
        end
        deactivate Ventas

    else Flujo B: La reserva expira (Pasan los 10 min sin pagar)
        Note over Ventas,DB: Tarea programada @Scheduled cada 1 min
        Ventas->>DB: Liberar asientos con tiempo vencido (EXPIRADA)
    end
```

---

## 3. Diagrama Entidad-Relación (DER) por Microservicio

```mermaid
erDiagram
    LUGARES ||--o{ SECTORES : tiene
    LUGARES ||--o{ EVENTOS : alberga
    EVENTOS ||--o{ EVENTO_PRECIOS_SECTORES : define
    SECTORES ||--o{ EVENTO_PRECIOS_SECTORES : tarifa

    LUGARES {
        Long id PK
        String nombre
        String direccion
        String ciudad
        Double latitud
        Double longitud
    }

    SECTORES {
        Long id PK
        String nombre
        Integer capacidad
        Boolean esNumerado
        Integer filas
        Integer asientosPorFila
        Long lugar_id FK
    }

    EVENTOS {
        Long id PK
        String nombre
        String descripcion
        String tipo
        String organizadorId
        DateTime fechaHora
        BigDecimal precioDesde
        String estado
        Long lugar_id FK
    }

    EVENTO_PRECIOS_SECTORES {
        Long id PK
        BigDecimal precio
        Long evento_id FK
        Long sector_id FK
    }

    RESERVAS ||--o{ ENTRADAS : contiene
    COMPRAS ||--o{ ENTRADAS : emite
    ENTRADAS ||--o{ DEVOLUCIONES : genera

    RESERVAS {
        Long id PK
        String clienteId
        Long eventoId
        DateTime fechaCreacion
        DateTime fechaExpiracion
        DateTime fechaEvento
        String estado
    }

    ENTRADAS {
        Long id PK
        Long eventoId
        Long sectorId
        Integer fila
        Integer asiento
        BigDecimal precio
        String claveAsiento UK
        String codigoQR
        String estado
        Long reserva_id FK
        Long compra_id FK
    }

    COMPRAS {
        Long id PK
        Long reservaId UK
        String clienteId
        Long eventoId
        BigDecimal montoTotal
        DateTime fechaCompra
        String medioPago
        String transaccionExternaId
    }

    DEVOLUCIONES {
        Long id PK
        String clienteId
        String motivo
        DateTime fechaSolicitud
        DateTime fechaResolucion
        String transaccionReintegroId
        String estado
        Long entrada_id FK
    }

    CUPOS_SECTOR {
        Long id PK
        Long eventoId
        Long sectorId
        Integer capacidad
        Integer ocupados
    }
```

`CUPOS_SECTOR` tiene `UNIQUE(eventoId, sectorId)`: una sola fila por sector no numerado de cada evento.

### 3.0 preferencias-service (MongoDB, `db_preferencias`)

```mermaid
erDiagram
    PREFERENCIAS {
        String _id PK "clienteId (sub del JWT)"
        String[] tiposEvento
        String[] artistasFavoritos "indexado"
        String ciudad "indexado"
        DateTime actualizadoEn
    }

    HISTORIAL_COMPRAS {
        ObjectId _id PK
        String clienteId UK "UNIQUE(clienteId, eventoId)"
        Long eventoId UK
        DateTime fechaCompra
    }
```

Son dos colecciones de documentos sin relación física entre sí: se vinculan por `clienteId`. Las listas
(`tiposEvento`, `artistasFavoritos`) van embebidas en el documento del cliente, sin tablas intermedias.

### 3.1 Separación por Base de Datos, Relaciones Lógicas entre Servicios y Datos Solapados

- **Tablas de `catalogo-service` (`db_catalogo`):** `LUGARES`, `SECTORES`, `EVENTOS` (junto con su colección `evento_participantes`) y `EVENTO_PRECIOS_SECTORES`.
- **Tablas de `ventas-service` (`db_ventas`):** `RESERVAS`, `ENTRADAS`, `COMPRAS`, `DEVOLUCIONES` y `CUPOS_SECTOR`.
- **Colecciones de `preferencias-service` (`db_preferencias`, MongoDB):** `preferencias` e `historial_compras`.
- **Relaciones lógicas de preferencias:** `historial_compras.eventoId` referencia a `EVENTOS` de catálogo y `clienteId` es el usuario del Gateway. Los datos del evento (nombre, fecha, ciudad) **no** se copian: se piden a catálogo al armar la recomendación, así nunca se sugiere un evento con datos viejos o ya cancelado.
- **Dato solapado:** `historial_compras` es una proyección mínima de `COMPRAS` de ventas (solo cliente y evento). La fuente de verdad sigue siendo ventas; la copia se mantiene con consistencia eventual (sección 8.3).
- **Relaciones lógicas entre microservicios (sin FK física):** `ventas-service` referencia a las entidades de `catalogo-service` únicamente mediante sus identificadores (`eventoId` y `sectorId` en `RESERVAS`, `ENTRADAS`, `COMPRAS` y `CUPOS_SECTOR`), manteniendo desacoplados los esquemas relacionales de cada microservicio.
- **Entidades y datos solapados / desnormalizados entre bases:**
  - `RESERVAS.fechaEvento`: al crear una reserva temporal, `ventas-service` consulta el evento en `catalogo-service` y almacena una copia de `fechaHora` del evento en `fechaEvento`. Esto permite validar localmente la regla de negocio de devoluciones (hasta 72 horas antes del evento) sin depender de una llamada adicional a catálogo en el flujo de devolución.
  - `CUPOS_SECTOR.capacidad` y `ENTRADAS.precio`: `ventas-service` persiste el cupo del sector general y el precio pactado al momento de la reserva/compra como registro transaccional e histórico (inmutable aunque el catálogo cambie a futuro) y para poder aplicar `SELECT ... FOR UPDATE` sobre `CUPOS_SECTOR` dentro de su propia base de datos.

---

## 4. Mecanismo contra la Doble Venta

Requisito (punto 5 de la consigna): una entrada nunca se vende dos veces, aunque muchos clientes intenten comprar
el mismo asiento (o el último lugar de una zona) al mismo tiempo, aunque haya **varias instancias** de
`ventas-service`, y aunque un cliente reintente el pago por un problema de conexión.

### 4.1 Por qué no alcanzaba el bloqueo pesimista anterior

La versión anterior hacía `SELECT ... FOR UPDATE` (`@Lock(PESSIMISTIC_WRITE)`) buscando las entradas ocupadas de
ese asiento y, si no encontraba ninguna, lo reservaba. El problema: **si el asiento está libre, la consulta no
devuelve filas, y un `FOR UPDATE` sin filas no bloquea nada**. Dos transacciones simultáneas ven "libre" y las dos
insertan su entrada.

Lo comprobamos con un test: de 20 pedidos simultáneos de la fila 1 asiento 1, **10 obtuvieron la reserva**.

### 4.2 Asientos numerados: restricción de unicidad en la base

- Cada entrada RESERVADA o VENDIDA guarda `clave_asiento = "eventoId-sectorId-fila-asiento"`.
- La columna tiene una restricción `UNIQUE` (`uk_entrada_asiento_activo`).
- Cuando el lugar se libera (pago rechazado, reserva vencida, devolución aprobada) la clave se pone en `NULL`.
  Varios `NULL` no violan un `UNIQUE`, así que ese asiento se puede volver a vender.
- Si dos pedidos llegan juntos, la base deja insertar a uno solo. El otro recibe una
  `DataIntegrityViolationException`, se hace rollback y `GlobalExceptionHandler` responde **409 Conflict**.

### 4.3 Sectores no numerados ("Campo"): fila de cupo bloqueada

- Hay una fila por (evento, sector) en `cupos_sector` con `capacidad` y `ocupados`.
- La crea `CupoSectorInicializador` la primera vez que alguien compra en ese sector, en una transacción propia.
  Si dos la quieren crear a la vez, el `UNIQUE(evento_id, sector_id)` deja una sola.
- Se crea **antes** de abrir la transacción de la reserva y con un `EntityManager` propio que se cierra enseguida.
  Al probar con PostgreSQL en Docker encontramos dos problemas que en H2 no aparecían:
  1. **Pool agotado:** si la fila se creaba con `REQUIRES_NEW` *dentro* de la transacción de la reserva, cada pedido
     necesitaba 2 conexiones a la vez. Con 30 compradores simultáneos y un pool de 10, todos quedaban esperando y
     fallaban a los 30 s.
  2. **Doble venta:** el pedido que creaba la fila la dejaba cargada en el `EntityManager` del request (open-in-view).
     Si otro comprador tomaba el lugar primero, el `SELECT ... FOR UPDATE` le devolvía igual su copia vieja
     (`ocupados = 0`) y un Campo de capacidad 1 llegaba a vender 2 lugares.
- Al reservar se hace `SELECT ... FOR UPDATE` sobre esa fila. **Como la fila existe**, el bloqueo sí funciona: el
  segundo comprador espera a que termine el primero y ve el valor actualizado de `ocupados`.
- Si no alcanzan los lugares, responde **409**. Al liberar, se descuenta de `ocupados`.

### 4.4 Reintento del pago sin cobrar dos veces

- `confirmarCompra` bloquea la reserva (`findByIdForUpdate`): si llegan dos "Pagar" a la vez, se atienden de a uno.
- Si la reserva ya está CONFIRMADA, se devuelve **la misma compra** y no se vuelve a llamar a la pasarela.
- `compras.reserva_id` es `UNIQUE`: una reserva nunca puede generar dos compras.
- `@Transactional(noRollbackFor = ResponseStatusException.class)`: si el pago se rechaza o la reserva venció,
  la liberación de los lugares se guarda aunque se responda con error.

### 4.5 Por qué funciona con varias instancias del servicio

Las tres reglas (`UNIQUE` del asiento, `FOR UPDATE` del cupo y `UNIQUE` de la compra) las hace cumplir **la base de
datos**, no la memoria del proceso Java. Si levantamos dos o más instancias de `ventas-service` contra la misma
base, todas compiten por las mismas filas y restricciones, así que el resultado es el mismo.
Un `synchronized` o un lock en memoria, en cambio, solo protegería dentro de una instancia.

### 4.6 Cómo se prueba

`ventas-service/src/test/java/com/ticketya/ventas_service/concurrencia/DobleVentaConcurrenteTest.java` levanta el
contexto de Spring con una base H2 real (no mocks de repositorio) y lanza los pedidos en hilos que arrancan a la
vez (`CountDownLatch`). Solo se simula el catálogo, que es otro microservicio.

| Test | Escenario | Resultado esperado |
|---|---|---|
| `muchasComprasSimultaneasDelMismoAsiento` | 50 clientes piden fila 1 asiento 1 | 1 éxito y 49 rechazos |
| `muchasComprasSimultaneasDelUltimoLugarDeUnaZona` | Campo con capacidad 5 y 4 ocupados; 50 clientes piden 1 lugar | 1 éxito, `ocupados = 5` |
| `pagoRechazadoLiberaElAsiento` | Se rechaza el pago y otro cliente pide el mismo asiento | El segundo lo consigue |
| `reintentosSimultaneosDelPagoGeneranUnaSolaCompra` | 10 confirmaciones simultáneas de la misma reserva | 1 sola compra; todas devuelven el mismo id |

Los tests cuentan aparte los rechazos esperados (409) y cualquier otro error: si un pedido falla por quedarse sin
conexiones, el test falla. Corren con el mismo pool que producción (10 conexiones) aunque lancen 50 hilos.

`DobleVentaHttpConcurrenteTest` repite el caso del Campo **entrando por HTTP** (MockMvc con JWT), como en producción,
sobre 5 sectores nuevos: 40 clientes simultáneos y capacidad 1 → exactamente un `201` y 39 `409`. Es el test que
reproduce los dos problemas de la sección 4.3.

Además, `VentasServiceTest.reintentoDePagoNoCobraDosVecesTest` verifica que en un reintento no se llame a la pasarela.

**Con todo el sistema en Docker (PostgreSQL):** 5 rondas de 50 compradores simultáneos por el último lugar de un
Campo y 50 por el mismo asiento numerado: siempre 1 reserva y el resto `409`.

Para correrlos: `cd ventas-service` y `./mvnw test` (en Windows `.\mvnw test`).

---

## 5. Cancelación de un Evento con Reintegro (Req. 7)

Cuando un administrador (o el organizador dueño) cancela un evento, todas sus entradas vendidas pasan a reintegro y se
avisa a los compradores. Como cada microservicio tiene su propia base, catálogo **no puede** modificar las entradas:
se lo pide a ventas por **REST síncrono** (`VentasClient`, mismo estilo que `CatalogoClient`).

```mermaid
sequenceDiagram
    autonumber
    actor Admin
    participant GW as API Gateway :8080
    participant Cat as catalogo-service :8081
    participant Ven as ventas-service :8082
    participant Pagos as Pasarela de Pagos Mock

    Admin->>GW: PUT /api/eventos/{id}/cancelar (Bearer JWT)
    GW->>Cat: Validar JWT, rol y usuario
    Cat->>Ven: POST /internal/eventos/{id}/cancelacion (X-Internal-Token)
    activate Ven
    Ven->>Ven: Reservas PENDIENTES → CANCELADA (se liberan los lugares)
    loop Por cada entrada VENDIDA
        Ven->>Pagos: procesarReintegro(transacción, precio)
        Pagos-->>Ven: REF-xxxx
        Ven->>Ven: Devolución APROBADA + entrada REINTEGRADA_POR_CANCELACION
    end
    Ven-->>Ven: Después del commit: aviso EVENTO_CANCELADO a notificaciones-service (asíncrono, ver sección 11)
    Ven-->>Cat: 200 {reservasCanceladas, entradasReintegradas, clientesNotificados}
    deactivate Ven
    alt ventas respondió OK
        Cat->>Cat: Evento → CANCELADO
        Cat-->>Admin: 200 OK
    else ventas no responde
        Cat-->>Admin: 503 (el evento NO se cancela)
    end
```

Decisiones:

- **Primero ventas, después catálogo.** Si ventas no responde, el evento sigue como estaba y se responde 503. Así nunca
  queda un evento CANCELADO con entradas vendidas sin reintegrar. (En la Entrega 2 esto se reemplaza por una saga con
  mensajería asíncrona y compensaciones.)
- **Idempotente.** Si la llamada se repite, ventas no encuentra entradas VENDIDAS ni reservas PENDIENTES y no reintegra
  dos veces.
- Si un cliente ya había pedido la devolución de una entrada, se **aprueba esa misma solicitud** en lugar de crear otra.
- `/internal/**` **no está enrutado en el API Gateway**: desde afuera no se puede disparar una cancelación masiva.
- Un borrador nunca vendió entradas, así que se cancela sin llamar a ventas. Un organizador solo puede cancelar sus eventos (403).

Pruebas: `EventoServiceCancelacionTest` (catálogo) y `VentasServiceTest.cancelacionDeEventoReintegraEntradasTest` /
`cancelacionApruebaDevolucionYaSolicitadaTest` (ventas).

---

## 6. Búsqueda y Ordenamiento (Req. 9)

Filtros combinables (todos opcionales, se combinan con AND y solo se muestran eventos PUBLICADOS):
`q` (texto libre en nombre, descripción o participantes), `tipo`, `organizadorId`, `participante`, `ciudad`,
`fechaDesde`, `fechaHasta`. Se arma con la Criteria API de JPA (`EventoSpecification`).

| Orden | Ejemplo | Cómo funciona |
|---|---|---|
| Fecha | `/api/eventos?ciudad=Tandil&sort=fechaHora,asc` | `Pageable` de Spring Data (es el orden por defecto) |
| Precio | `/api/eventos?ciudad=Tandil&sort=precioDesde,asc` | `precioDesde` = precio del sector más barato, guardado en `eventos` al crear el evento |
| Relevancia | `/api/eventos?q=piojos&orden=relevancia` | Puntaje: texto en el nombre = 3, en un participante = 2, en la descripción = 1. A igual puntaje, primero el más próximo |

`precioDesde` es un dato **desnormalizado** (se podría calcular con un JOIN a `evento_precios_sectores`), pero tenerlo
en la tabla permite ordenar y paginar con una simple columna.

Pruebas: `EventoRepositoryBusquedaTest.busquedaOrdenadaPorPrecioTest` y `busquedaPorRelevanciaTest`.

---

## 7. Suspensión de Eventos (Req. 3)

Los administradores pueden suspender cualquier evento publicado o agotado, y después reactivarlo.

| Acción | Endpoint | Rol | Transición |
|---|---|---|---|
| Publicar | `PUT /api/eventos/{id}/publicar` | ORGANIZADOR (dueño) | BORRADOR → PUBLICADO |
| Suspender | `PUT /api/eventos/{id}/suspender` | ADMIN | PUBLICADO / AGOTADO → SUSPENDIDO |
| Reactivar | `PUT /api/eventos/{id}/reactivar` | ADMIN | SUSPENDIDO → PUBLICADO |
| Cancelar | `PUT /api/eventos/{id}/cancelar` | ADMIN u ORGANIZADOR (dueño) | cualquiera salvo CANCELADO / FINALIZADO → CANCELADO |

Con otro rol se responde `403`, y si el estado no permite la transición, `409`.

Mientras está suspendido, el evento no aparece en la búsqueda (solo se listan PUBLICADOS) y `ventas-service`
rechaza nuevas reservas con `409`: al crear la reserva ya consulta el evento a catálogo y ahora también mira su estado.
Las entradas ya vendidas se mantienen; si el evento no vuelve a publicarse, se cancela y se reintegran (sección 5).

Pruebas: `EventoServiceCancelacionTest.suspenderYReactivarEventoTest`, `noSePuedeSuspenderUnBorradorTest` y
`VentasServiceTest.reservaEnEventoSuspendidoTest`.


---

## 8. Preferencias y Recomendaciones con MongoDB (Req. 10)

### 8.1 Por qué MongoDB y para qué datos

La consigna pide al menos una base NoSQL. La usamos en `preferencias-service`, que guarda **las preferencias de
cada cliente** y **el historial de compras** que alimenta las recomendaciones.

| Necesidad | Por qué encaja MongoDB |
|---|---|
| Las preferencias de un cliente son listas (tipos, artistas) | Se guardan **embebidas** en un solo documento. En SQL harían falta dos tablas intermedias y JOINs para leer algo que siempre se lee entero. |
| El esquema va a crecer (géneros, rango de precios, horarios...) | Los documentos no necesitan migraciones: un campo nuevo simplemente aparece. |
| "Quienes compraron X también compraron Y" | Se resuelve con el **aggregation pipeline** (`$match` → `$group` → `$sort`) sobre `historial_compras`, dentro de la base. |
| Avisar a los fans de un artista en su ciudad (Req. 11) | Índices sobre `artistasFavoritos` (índice multikey sobre el array) y `ciudad`. |
| No hace falta transacción con otras entidades | Cada escritura toca un solo documento, que en MongoDB es atómica. |

Lo que **no** pusimos en MongoDB: las reservas, entradas y compras siguen en una base relacional (ventas), porque ahí
sí necesitamos transacciones ACID, `UNIQUE` y `SELECT ... FOR UPDATE` para impedir la doble venta (sección 4).

### 8.2 Cómo se calcula la recomendación (versión simplificada)

`GET /api/recomendaciones` suma puntos a cada evento candidato:

| Fuente | Puntos |
|---|---|
| Otros clientes que compraron alguno de mis mismos eventos también compraron este | +3 por cada cliente |
| Participa un artista favorito | +3 |
| Es de un tipo de evento que elegí | +1 |
| Es en mi ciudad | +1 |

Solo se devuelven eventos **PUBLICADOS y futuros** que el cliente todavía no compró, ordenados por puntaje y luego
por fecha. Cada resultado trae los `motivos`, para que el cliente entienda por qué se le sugiere. Si el cliente no tiene
historial ni preferencias, se devuelven los próximos eventos (de su ciudad si la cargó).

`GET /api/recomendaciones/eventos/{id}` es la versión pública de "quienes compraron este evento también compraron...".

**Simplificaciones (permitidas por la consigna):** los pesos son fijos y se calculan en cada pedido; no hay un modelo
de machine learning ni un proceso batch. Para el volumen del TP la agregación tarda milisegundos. Con más datos, el
paso natural sería precalcular las co-compras periódicamente y guardarlas en otra colección.

### 8.3 Cómo llega el historial: comunicación asíncrona y consistencia eventual

```mermaid
sequenceDiagram
    autonumber
    actor Cliente
    participant Ventas as ventas-service
    participant DBV as db_ventas (H2)
    participant Pref as preferencias-service
    participant Mongo as db_preferencias (MongoDB)

    Cliente->>Ventas: POST /api/compras/confirmar
    Ventas->>DBV: Guardar compra y entradas (transacción)
    Ventas-->>Cliente: 200 OK con QR
    Note over Ventas: AFTER_COMMIT, en otro hilo (@Async)
    Ventas-)Pref: POST /internal/compras {clienteId, eventoId}
    Pref->>Mongo: insert historial_compras (UNIQUE clienteId+eventoId)
    alt preferencias caído
        Ventas->>Ventas: log [HISTORIAL_COMPRA_FALLIDO], la compra no se ve afectada
    end
```

- **Fire-and-forget:** `VentasServices.confirmarCompra` publica un `CompraConfirmadaEvent`. `HistorialComprasListener`
  lo procesa con `@TransactionalEventListener(AFTER_COMMIT)` y `@Async`: solo avisa si la compra quedó guardada, y el
  cliente no espera a preferencias para recibir sus entradas.
- **Consistencia eventual:** el historial puede atrasarse unos milisegundos, o perderse un aviso si preferencias está
  caído. Es aceptable porque es un dato secundario: la compra (fuente de verdad) vive en ventas con consistencia fuerte.
- **Idempotencia:** el índice único `(clienteId, eventoId)` hace que un aviso repetido no duplique el historial
  (responde `200` en lugar de `201`). Eso permite agregar reintentos más adelante sin riesgo.
- **Timeouts:** las llamadas ventas → preferencias y preferencias → catálogo tienen un timeout de 2 s. Si catálogo no
  responde, las recomendaciones salen con los eventos que se pudieron obtener, en lugar de fallar.
- El `X-Correlation-Id` viaja dentro del evento, porque el listener corre en otro hilo y no tiene el MDC del request.

### 8.4 Cómo se prueba

Las pruebas de `preferencias-service` usan un **MongoDB real** levantado con Testcontainers (`mongo:7`); el catálogo se
simula. Si Docker no está corriendo, se saltean en vez de fallar.

| Test | Qué verifica |
|---|---|
| `RecomendacionServiceTest.recomiendaLoQueCompraronOtrosClientesConMisMismosEventos` | La agregación ordena por clientes en común y excluye lo ya comprado |
| `RecomendacionServiceTest.usaPreferenciasYNoRecomiendaEventosCanceladosNiPasados` | Puntaje por artista, tipo y ciudad; filtra cancelados y pasados |
| `RecomendacionServiceTest.siCatalogoNoRespondeDevuelveListaVaciaSinFallar` | Fallback cuando catálogo no responde |
| `RecomendacionServiceTest.tambienCompraronParaUnEvento` | "También compraron" público |
| `RecomendacionServiceTest.registrarDosVecesLaMismaCompraNoDuplicaElHistorial` | Idempotencia del aviso de ventas |
| `RecomendacionServiceTest.interesadosEnArtistaSinDistinguirMayusculas` | Búsqueda de fans por artista y ciudad |
| `PreferenciasServiceApplicationTests.soloElClientePuedeUsarPreferenciasYRecomendaciones` | 403 para ORGANIZADOR, ADMIN y PERSONAL_ACCESO |
| `PreferenciasServiceApplicationTests.endpointInternoExigeCredencialYEsIdempotente` | `/internal/**` exige `X-Internal-Token` |
| `VentasServiceTest.compraConPagoAprobadoTest` / `reintentoDePagoNoCobraDosVecesTest` | Ventas publica el evento al comprar, y no lo repite en un reintento |


---

## 9. Despliegue con Docker

Todo el sistema se levanta con un solo comando desde la raíz del repositorio:

```bash
docker compose up --build
```

```mermaid
graph LR
    U(["Cliente / Postman"]) -->|":8080"| GW["api-gateway"]
    subgraph red ["Red interna de docker-compose (los servicios no publican puertos)"]
        GW --> CAT["catalogo-service"]
        GW --> VEN["ventas-service"]
        GW --> PREF["preferencias-service"]
        GW --> NOT["notificaciones-service"]
        VEN --- RED[("redis<br/>redis:7")]
        NOT --- PGN[("db-notificaciones<br/>postgres:16")]
        GW --- PGG[("db-gateway<br/>postgres:16")]
        CAT --- PGC[("db-catalogo<br/>postgres:16")]
        VEN --- PGV[("db-ventas<br/>postgres:16")]
        PREF --- MON[("db-preferencias<br/>mongo:7")]
    end
```

| Contenedor | Imagen | Puerto publicado | Volumen |
|---|---|---|---|
| `api-gateway` | `./api-gateway/Dockerfile` | **8080** (único punto de entrada) | — |
| `catalogo-service` | `./catalogo-service/Dockerfile` | — | — |
| `ventas-service` | `./ventas-service/Dockerfile` | — | — |
| `preferencias-service` | `./preferencias-service/Dockerfile` | — | — |
| `notificaciones-service` | `./notificaciones-service/Dockerfile` | — | — |
| `db-gateway`, `db-catalogo`, `db-ventas`, `db-notificaciones` | `postgres:16-alpine` | — | uno por base |
| `redis` | `redis:7-alpine` | — | — (la fila no necesita sobrevivir a un reinicio) |
| `db-preferencias` | `mongo:7` | — | `db-preferencias-data` |

Decisiones:

- **Una imagen por microservicio**, con un `Dockerfile` de dos etapas: la primera compila el `.jar` con Maven
  (y cachea las dependencias en una capa aparte para no bajarlas en cada build) y la segunda solo lleva el JRE y el
  `.jar`, así la imagen final es más chica y no incluye el código fuente ni Maven.
- **Una base por microservicio, cada una en su contenedor y con su volumen.** Ningún servicio puede leer la base de
  otro: solo se comunican por REST.
- **PostgreSQL en Docker, H2 para desarrollo local.** El código es el mismo; el compose cambia la conexión por variables
  de entorno (`SPRING_DATASOURCE_URL`, `SPRING_JPA_DATABASE_PLATFORM`, etc.). Los tests siguen usando H2 en memoria.
- **Las URLs entre servicios son variables** (`CATALOGO_URL`, `VENTAS_URL`, `PREFERENCIAS_URL`, `NOTIFICACIONES_URL`, `MONGODB_URI`, `REDIS_HOST`). Por
  defecto apuntan a `localhost` y en el compose al nombre del contenedor, que Docker resuelve por DNS interno.
- **Solo el gateway publica un puerto.** Los microservicios y las bases quedan en la red interna, así nadie puede
  saltearse el gateway ni la validación del JWT, ni llamar a `/internal/**` desde afuera.
- **Orden de arranque:** cada servicio espera a que su base esté *healthy* (`pg_isready` / `ping` de Mongo).
- **Secretos:** `JWT_SECRET` e `INTERNAL_SERVICE_SECRET` se comparten entre los contenedores. El compose trae valores de
  desarrollo que se pueden reemplazar con un archivo `.env`.

---

## 10. Resiliencia ante fallas de servicios externos

El enunciado pide reintentos, timeouts y fallback para la pasarela de pagos y las notificaciones. Se usa
**Resilience4j** (librería, sin configuración mágica) envuelta en una clase propia, `LlamadaResiliente`, que aplica
los tres mecanismos en este orden:

```
Retry( CircuitBreaker( TimeLimiter( llamada ) ) )
```

| Mecanismo | Qué hace | Por qué |
|---|---|---|
| **Timeout** (`TimeLimiter`) | Corta la llamada si tarda más de N ms y la cuenta como falla | Un servicio colgado no deja hilos ni conexiones a la base esperando |
| **Circuit breaker** | Si en las últimas 10 llamadas falla el 50% o más, se "abre" y durante un tiempo rechaza al instante sin llamar | No seguimos esperando timeouts contra algo que sabemos caído, y le damos aire para recuperarse |
| **Reintentos con backoff exponencial** | Reintenta las fallas transitorias (200 ms, 400 ms, ...). No reintenta si el circuito está abierto ni si el error es del pedido (4xx) | Las fallas de red suelen durar poco |

| Servicio | Timeout | Intentos | Circuito abierto | Fallback |
|---|---|---|---|---|
| Pasarela de pagos (ventas) | 2 s | 3 | 15 s | **503** y la reserva sigue vigente hasta su vencimiento: el cliente vuelve a pagar más tarde. No se liberan los lugares porque no sabemos si se cobró |
| Notificaciones (ventas y catálogo) | 2-3 s | 3 | 30 s | El aviso se guarda en `notificaciones_pendientes` (ventas) y una tarea lo reenvía cada minuto. La compra nunca se deshace |
| Catálogo (desde ventas) | 3 s | — | — | 503 con un mensaje claro (antes un 404 de catálogo terminaba en 401) |
| Cualquier microservicio (desde el gateway) | conexión 2 s, respuesta 15 s | — | — | 503 en formato ProblemDetail (`ServicioCaidoHandler`), antes era un 500 |

**Reintentar un cobro es seguro gracias a las claves de idempotencia.** Cada llamada a la pasarela lleva una clave
(`reserva-{id}`, `devolucion-{id}`, `entrada-{id}`). Si un intento cobró pero la respuesta se perdió, el reintento
recibe la misma transacción en lugar de cobrar otra vez. Lo mismo con las notificaciones (`compra-{id}`,
`cancelado-{eventoId}`, ...): notificaciones-service guarda la clave con un UNIQUE y descarta los repetidos.

**Fallas simuladas** para la demo: `ticketya.pasarela.porcentaje-fallas` y `latencia-ms` en ventas, y
`NOTIFICACIONES_PORCENTAJE_FALLAS` en el compose. También se puede frenar un contenedor
(`docker compose stop notificaciones-service`): las compras siguen respondiendo en ~30 ms y en el log de ventas se ve
`[REINTENTO]`, `[CIRCUIT_BREAKER] CLOSED to OPEN`, `[NOTIFICACION_PENDIENTE]` y, al volver a levantarlo,
`[NOTIFICACION_REENVIADA]`.

Pruebas: `PasarelaPagosClientTest` (reintento, rechazo sin reintento, timeout, circuito que se abre, idempotencia),
`NotificacionesClientTest` (contra un servidor HTTP de prueba: reintenta 503, no reintenta 400, circuito abierto),
`NotificacionesListenerTest` (aviso pendiente y reenvío) y `VentasServiceTest.pasarelaNoDisponibleMantieneLaReservaTest`.

---

## 11. Notificaciones (Req. 11)

Nuevo microservicio **notificaciones-service** (puerto 8084, PostgreSQL propio). Envía (simula) email y push y guarda
cada aviso para que el usuario lo vea en `GET /api/notificaciones`.

| Aviso | Quién lo dispara | A quién llega |
|---|---|---|
| `COMPRA_CONFIRMADA` | ventas, al confirmar el pago | al comprador |
| `EVENTO_CANCELADO` | ventas, al procesar la cancelación | a cada cliente al que se le reintegró |
| `EVENTO_MODIFICADO` | catálogo, al suspender o reactivar | notificaciones le pide a ventas los compradores (`/internal/eventos/{id}/compradores`) |
| `ARTISTA_FAVORITO` | catálogo, al publicar | notificaciones le pide a preferencias los clientes que siguen a algún participante **y viven en la ciudad del lugar** |

```mermaid
sequenceDiagram
    autonumber
    actor Org as Organizador
    participant Cat as catalogo-service
    participant Not as notificaciones-service
    participant Pref as preferencias-service
    Org->>Cat: PUT /api/eventos/{id}/publicar
    Cat->>Cat: Evento → PUBLICADO (commit)
    Cat-->>Org: 200 OK (no espera a notificaciones)
    Cat-)Not: POST /internal/eventos-publicados (otro hilo, con reintentos)
    Not->>Pref: GET /internal/preferencias/interesados?artista=...&ciudad=...
    Pref-->>Not: [clienteId, ...]
    Not->>Not: Guarda un aviso por cliente (clave única) y lo "envía" ([EMAIL] / [PUSH] en el log)
```

Decisiones:

- **Asíncrono y después del commit** (`@TransactionalEventListener(AFTER_COMMIT)` + `@Async`). El aviso sale solo si
  la operación quedó guardada, y ni la compra ni la publicación esperan a notificaciones.
- **Las dependencias apuntan hacia notificaciones** y no al revés: ventas y catálogo le avisan qué pasó, y
  notificaciones resuelve a quién avisar consultando a preferencias o a ventas. Si esa consulta falla responde 503 y
  quien llamó reintenta (no se manda una lista vacía, que se confundiría con "no hay a quién avisar").
- **Idempotente por destinatario:** clave `{aviso}:{cliente}` con UNIQUE. Los reintentos no duplican avisos.
- **Simplificación:** el envío real (SendGrid, Firebase) se reemplaza por un log. En producción la comunicación
  asíncrona iría por un broker de mensajes (RabbitMQ/Kafka) en lugar de REST + reintentos + tabla de pendientes.

Pruebas: `NotificacionesIntegracionTest` (compra, reintento sin duplicar, fans de la ciudad, compradores, 503 si
preferencias no responde, seguridad).

---

## 12. Fila virtual para eventos de alta demanda (Req. 6)

Un evento se marca de alta demanda al crearlo (`"altaDemanda": true`). Para esos eventos **solo puede reservar quien
tiene turno** en la fila virtual; el resto recibe 403 con la indicación de entrar a la fila.

```mermaid
sequenceDiagram
    autonumber
    actor C as Cliente
    participant Ven as ventas-service
    participant R as Redis
    C->>Ven: POST /api/fila/eventos/{id}
    Ven->>R: ZADD NX fila:{id}:espera (orden de llegada)
    Ven-->>C: EN_ESPERA, posición 1532, espera estimada 155 s
    loop cada 5 s (tarea programada)
        Ven->>R: quita turnos vencidos y hace ZPOPMIN de la próxima tanda
        Ven->>R: ZADD fila:{id}:turnos (cliente → vence en 10 min)
    end
    C->>Ven: GET /api/fila/eventos/{id} (el front consulta cada pocos segundos)
    Ven-->>C: HABILITADO hasta las 21:10
    C->>Ven: POST /api/reservas → se verifica el turno → 201
    C->>Ven: POST /api/compras/confirmar → 200 y se libera el turno para el siguiente
```

| Parámetro (`ticketya.fila.*`) | Valor | Significado |
|---|---|---|
| `tanda` | 50 | clientes que pasan por ciclo |
| `intervalo-ms` | 5000 | cada cuánto pasa una tanda |
| `turno-minutos` | 10 | tiempo para reservar una vez habilitado |
| `max-habilitados` | 200 | tope de clientes con turno a la vez |

Decisiones:

- **Por qué Redis:** la fila tiene que ser la misma para todas las instancias de ventas-service (si se escala
  horizontalmente). Redis tiene estructuras ordenadas (ZSET) con operaciones atómicas y muy rápidas: `ZADD NX` hace que
  entrar dos veces no te mande al final, y `ZPOPMIN` garantiza que dos instancias nunca habiliten al mismo cliente.
- **Carga acotada sobre la base:** aunque haya miles esperando, nunca hay más de `max-habilitados` clientes con turno,
  así que la base de ventas (con su bloqueo contra la doble venta) recibe una cantidad controlada de reservas.
- **Turnos que vencen:** si un habilitado no compra, su turno vence y libera el lugar. Al confirmar la compra se libera
  enseguida.
- **Si Redis se cae, la fila responde 503** en lugar de dejar pasar a todos: para un evento de alta demanda es
  preferible frenar la venta unos segundos que perder el control de la carga. Los eventos normales no usan Redis.
- **Simplificaciones:** el cliente consulta su estado por polling (no WebSocket); la espera estimada es aproximada
  (tandas × intervalo); y el gateway no limita pedidos por IP (rate limiting), que sería el complemento natural.

Pruebas: `FilaVirtualRedisTest` contra un **Redis real** con Testcontainers (orden de llegada, tandas, tope de
habilitados, una fila por evento, 1000 entradas simultáneas sin duplicados; se saltea si no hay Docker) y
`VentasServiceTest.reservaEnEventoDeAltaDemandaSinTurnoTest` / `ConTurnoTest`.

