# Spec Delta

## ADDED Requirements

### Requirement: Avisos al cliente
El sistema SHALL notificar por email y push la compra confirmada, la cancelación o el cambio de un evento y la publicación de un evento de un artista favorito en la ciudad del cliente.

#### Scenario: Artista favorito en mi ciudad
- **WHEN** se publica un evento de un artista que el cliente tiene como favorito, en la ciudad de sus preferencias
- **THEN** el cliente MUST recibir una notificación ARTISTA_FAVORITO, y los fans de otras ciudades no

#### Scenario: Sin duplicados
- **WHEN** el mismo aviso llega dos veces por un reintento
- **THEN** el cliente MUST recibirlo una sola vez

#### Scenario: Ver mis notificaciones
- **WHEN** un usuario autenticado consulta `GET /api/notificaciones`
- **THEN** MUST ver solo las propias
