# Propuesta: Despliegue con Docker (Entrega 2)

## 1. Contexto
La Entrega 2 exige que cada microservicio, cada base de datos y el gateway corran en su propio contenedor, y que todo el sistema se levante con un único `docker-compose.yml`.

## 2. Alcance
- Un `Dockerfile` de dos etapas (build con Maven + runtime con JRE) por microservicio y para el gateway.
- PostgreSQL en contenedor para gateway, catálogo y ventas (una base por servicio) y MongoDB para preferencias.
- URLs entre servicios y conexiones a base configurables por variables de entorno.
- Solo el gateway publica un puerto.

## 3. Fuera de alcance
- Escalado con varias réplicas y balanceo (se puede hacer con `docker compose up --scale ventas-service=2` detrás de un balanceador, queda para la prueba de carga).
- Orquestadores como Kubernetes.
