# Arquitectura – Sistema de monitoreo de contaminación del aire

Plataforma web para analizar la concentración de contaminantes atmosféricos por zonas
(ver requerimientos RF-01 a RF-10).

## Stack
- **Base de datos:** PostgreSQL 16 + PostGIS (geometrías en SRID 4326, lon/lat).
- **Backend:** Spring Boot 3.3, Java 21, Maven, Spring Data JPA, Flyway.
- **Frontend:** React 18 + Vite + Leaflet (mapas 2D). 3D (Cesium/Three.js) en Fase 6.
- **Despliegue:** Docker Compose (db, backend, frontend/nginx).

## Convenciones
- Código y nombres de tablas en español; paquetes Java bajo `com.monitoreo.aire`.
- Un paquete por módulo: `seguridad`, `estaciones`, `mediciones`, `mapas`, `reportes`.
- API REST bajo `/api/...`, JSON.
- El esquema de BD SOLO cambia con migraciones Flyway nuevas (`V3__...sql`). Nunca editar V1/V2.
- Las mediciones reales y las estimaciones interpoladas NUNCA se mezclan en la misma tabla
  y se muestran con estilo visual distinto (consideración de RF-06).
- Contraseñas siempre con BCrypt. Roles: ADMINISTRADOR, TECNICO, ANALISTA, CONSULTA.

## Fases
0. Fundamentos (HECHA): Docker, BD + PostGIS, esqueleto backend y frontend, `/api/health`.
1. Seguridad (RF-10): login (JWT), usuarios, roles.
2. Estaciones y geografía (RF-01, RF-03).
3. Mediciones y meteorología (RF-04, RF-05) + importación CSV/Excel.
4. Mapas de contaminación (RF-06): IDW, luego Kriging.
5. Zonas críticas y comparación temporal (RF-07, RF-08).
6. Terreno 3D (RF-02).
7. Reportes PDF (RF-09) y pulido.

## Regla de trabajo
Implementar una fase a la vez, con pruebas y el proyecto levantando con `docker compose up`
antes de pasar a la siguiente.
