# Spec Delta

## ADDED Requirements

### Requirement: Fila virtual en eventos de alta demanda
En un evento con `altaDemanda` solo SHALL poder reservar un cliente con turno vigente de la fila virtual.

#### Scenario: Reservar sin turno
- **WHEN** un cliente sin turno intenta reservar en un evento de alta demanda
- **THEN** el sistema MUST responder 403 indicando que entre a la fila

#### Scenario: Orden de llegada y tandas
- **WHEN** varios clientes entran a la fila
- **THEN** MUST habilitarse en orden de llegada, de a una tanda por intervalo, sin superar el tope de habilitados a la vez

#### Scenario: Volver a entrar
- **WHEN** un cliente que ya está en la fila vuelve a entrar
- **THEN** MUST conservar su posición
