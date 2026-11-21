# Spec Delta

## ADDED Requirements

### Requirement: Sistema completo con un solo comando
El sistema SHALL levantarse completo con `docker compose up --build`.

#### Scenario: Arranque
- **WHEN** se ejecuta `docker compose up --build` en la raíz
- **THEN** MUST quedar accesible la API en http://localhost:8080 con los tres microservicios y sus bases

### Requirement: Aislamiento de servicios y bases
Cada microservicio y cada base SHALL correr en su propio contenedor, y solo el gateway SHALL publicar un puerto.

#### Scenario: Acceso directo a un microservicio
- **WHEN** un cliente externo intenta llamar a un microservicio sin pasar por el gateway
- **THEN** no MUST poder hacerlo, porque el puerto no está publicado

### Requirement: No doble venta con PostgreSQL
El mecanismo contra la doble venta SHALL funcionar igual sobre PostgreSQL.

#### Scenario: Último lugar de un Campo
- **WHEN** 50 clientes piden al mismo tiempo el único lugar libre de un sector no numerado
- **THEN** exactamente uno MUST obtenerlo y el resto MUST recibir 409
