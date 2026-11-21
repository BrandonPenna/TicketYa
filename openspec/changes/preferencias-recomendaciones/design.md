# Diseño: Preferencias y Recomendaciones

Ver `docs/arquitectura.md`, sección 8 (justificación de MongoDB, algoritmo, diagrama de secuencia asíncrono y pruebas) y sección 3.0 (modelo de documentos).

- Colecciones: `preferencias` (_id = clienteId, listas embebidas) e `historial_compras` (índice único clienteId + eventoId).
- Co-compras con aggregation pipeline (`$match`, `$group`, `$sort`, `$limit`) sobre `historial_compras`.
- ventas publica `CompraConfirmadaEvent`; `HistorialComprasListener` lo envía con `@TransactionalEventListener(AFTER_COMMIT)` + `@Async`.
- Comunicación interna con `X-Internal-Token`; timeouts de 2 s en ventas → preferencias y preferencias → catálogo.
