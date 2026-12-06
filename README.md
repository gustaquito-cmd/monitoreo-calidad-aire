# Monitoreo de calidad del aire

## Levantar todo (necesitas Docker)
```bash
docker compose up --build
```
- Frontend: http://localhost:3000
- Backend: http://localhost:8080/api/health
- PostgreSQL: localhost:5433 (usuario/clave en `.env`)

El archivo `.env` debe incluir `DB_NAME`, `DB_USER`, `DB_PASSWORD` y `JWT_SECRET`.
`JWT_SECRET` debe ser una clave aleatoria de al menos 32 bytes codificada en base64,
estable entre reinicios y distinta por entorno. Nunca se debe versionar.
Cambiarla invalida los tokens existentes.

El registro `POST /api/auth/register` acepta `nombre`, `email` y `password`
y asigna exclusivamente el rol `CONSULTA`. `POST /api/auth/login` devuelve
un JWT válido por una hora y `GET /api/auth/me` requiere `Authorization: Bearer <token>`.
No se crean cuentas de administrador automáticamente. La sesión del navegador
se conserva solo en la pestaña; cerrar sesión elimina el token del navegador,
pero no revoca copias del token antes de su vencimiento.

La sección Estaciones permite consultar registros activos e inactivos. ADMIN y
TECNICO pueden crearlos y editarlos; solo ADMIN puede activar o desactivar.
La API autenticada ofrece `GET /api/estaciones`, `GET /api/estaciones/{id}`,
`POST /api/estaciones`, `PUT /api/estaciones/{id}`, `DELETE /api/estaciones/{id}`
(desactivación lógica) y `PATCH /api/estaciones/{id}/estado` con `{"activa":true}`
o `{"activa":false}`. Las coordenadas se guardan en PostGIS con SRID 4326;
la zona y la elevación son opcionales.

Detener: `docker compose down` (conserva datos). Borrar datos: `docker compose down -v`.

## Modo desarrollo (con recarga automática)
```bash
docker compose up -d db                # solo la base de datos
cd backend && mvn spring-boot:run      # backend en :8080
cd frontend && npm install && npm run dev   # frontend en :5173
```

En desarrollo local, define `DB_PASSWORD` y `JWT_SECRET` como variables de
entorno antes de ejecutar el backend.

Más detalles en `docs/ARQUITECTURA.md`.
