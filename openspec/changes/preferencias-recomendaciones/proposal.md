# Propuesta: Preferencias y Recomendaciones (Entrega 2)

## 1. Contexto y Problema
La consigna (Req. 10) pide registrar las preferencias de los clientes (tipos de evento, artistas favoritos, ciudad) y sugerir eventos según su historial, al estilo "quienes compraron entradas para este evento también compraron para...". Además, la Entrega 2 exige que al menos un microservicio use una base NoSQL, justificando la elección.

## 2. Alcance
- Nuevo microservicio `preferencias-service` (puerto 8083) con base **MongoDB** propia.
- El cliente consulta y guarda sus preferencias; el id del cliente sale del JWT.
- Recomendaciones personalizadas y "también compraron" público para un evento.
- `ventas-service` avisa cada compra confirmada a preferencias en forma **asíncrona** (fire-and-forget, después del commit).
- Endpoint interno para obtener los clientes interesados en un artista y ciudad (lo va a usar notificaciones, Req. 11).

## 3. Fuera de alcance (simplificaciones)
- Sin machine learning ni pesos aprendidos: puntaje fijo calculado en cada pedido.
- Sin reintentos ni cola de mensajes para el aviso de compras (se agregan en el cambio de resiliencia). El endpoint ya es idempotente para permitirlo.

## 4. Criterios de Éxito
- Solo el rol CLIENTE accede a sus preferencias y recomendaciones (403 para el resto).
- Una falla de preferencias no afecta la compra.
- Pruebas con MongoDB real (Testcontainers).
