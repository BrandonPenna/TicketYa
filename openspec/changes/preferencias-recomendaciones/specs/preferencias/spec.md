# Spec Delta

## Purpose

Registra las preferencias de los clientes y sugiere eventos según preferencias e historial de compras.

## ADDED Requirements

### Requirement: Preferencias del Cliente
El sistema SHALL permitir a un CLIENTE guardar y consultar sus tipos de evento, artistas favoritos y ciudad.

#### Scenario: El cliente guarda sus preferencias
- **WHEN** un cliente autenticado envía sus preferencias
- **THEN** el sistema MUST guardarlas asociadas al usuario del token, descartando repetidos y valores vacíos

#### Scenario: Otro rol intenta usar preferencias
- **WHEN** un ORGANIZADOR, ADMIN o PERSONAL_ACCESO consulta o modifica preferencias
- **THEN** el sistema MUST responder 403

#### Scenario: Tipo de evento inválido
- **WHEN** el cliente envía un tipo que no existe
- **THEN** el sistema MUST responder 400

### Requirement: Recomendaciones Personalizadas
El sistema SHALL sugerir eventos publicados y futuros, combinando lo que compraron otros clientes con los mismos eventos y las preferencias del cliente.

#### Scenario: Recomendación por historial
- **WHEN** otros clientes que compraron mis mismos eventos también compraron otro evento
- **THEN** ese evento MUST aparecer, con más puntaje cuantos más clientes en común tenga

#### Scenario: No se recomiendan eventos no vigentes
- **WHEN** un evento está cancelado, ya pasó o el cliente ya lo compró
- **THEN** el sistema MUST excluirlo de las recomendaciones

#### Scenario: Catálogo no disponible
- **WHEN** catalogo-service no responde dentro del timeout
- **THEN** el sistema MUST responder igual, con los eventos que pudo obtener

### Requirement: Historial de Compras Asíncrono
El sistema SHALL registrar cada compra confirmada en el historial sin demorar ni afectar la compra.

#### Scenario: Aviso repetido
- **WHEN** ventas avisa dos veces la misma compra
- **THEN** el historial MUST guardarla una sola vez

#### Scenario: Preferencias caído
- **WHEN** preferencias-service no está disponible al confirmar una compra
- **THEN** la compra MUST confirmarse igual y el fallo MUST quedar registrado en el log
