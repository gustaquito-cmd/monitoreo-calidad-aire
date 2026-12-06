# Monitoreo de calidad del aire

## Levantar todo (necesitas Docker)
```bash
docker compose up --build
```
- Frontend: http://localhost:3000
- Backend: http://localhost:8080/api/health
- PostgreSQL: localhost:5433 (usuario/clave en `.env`)

Detener: `docker compose down` (conserva datos). Borrar datos: `docker compose down -v`.

## Modo desarrollo (con recarga automática)
```bash
docker compose up -d db                # solo la base de datos
cd backend && mvn spring-boot:run      # backend en :8080
cd frontend && npm install && npm run dev   # frontend en :5173
```

Más detalles en `docs/ARQUITECTURA.md`.
