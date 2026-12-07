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

Terreno 3D permite a todos los roles cargar localmente, sin enviar al servidor,
un GeoTIFF `.tif`/`.tiff` georreferenciado en EPSG:4326 o un ESRI ASCII Grid
`.asc` cuyas coordenadas se asumen WGS84. Los archivos admiten hasta 50 MiB y
10 millones de píxeles; se remuestrean a un máximo de 40.000 vértices. Los
valores NoData forman huecos y las elevaciones se asumen en metros. Se conservan
la extensión y los extremos originales en la información mostrada; al reducir,
los extremos globales se asignan al vértice válido cercano cuando es posible.
La superficie puede suavizar detalles y omitir extremos aislados por NoData.
GeoTIFF rotados, con ejes
invertidos o CRS distinto/desconocido no están soportados.
El ratón permite rotar, acercar y desplazar; también hay reset de cámara y
exageración vertical. Se muestran estaciones dentro de la extensión, usando
su elevación registrada o un muestreo bilineal del terreno reducido. Cuando no
hay elevación registrada ni datos del terreno en el punto, se omite la estación.
El marcador se coloca por encima de la superficie aunque la elevación registrada
sea menor; el panel conserva el valor real. El color representa elevación,
no contaminación. El visor requiere WebGL.

Medición orientativa local con ASC sintéticos y Node 24 (una ejecución, sin
incluir lectura de archivo ni GPU):

| Raster | Parseo | Reducción | Vértices | Arrays fuente / render |
|---|---:|---:|---:|---:|
| 100 × 100 | 3,37 ms | 8,62 ms | 10.000 | 90 / 90 KB |
| 300 × 300 | 7,56 ms | 7,78 ms | 40.000 | 810 / 360 KB |
| 600 × 600 | 26,22 ms | 14,60 ms | 40.000 | 3.240 / 360 KB |

La sección Mediciones permite filtrar por estación, contaminante y rango de fechas.
`GET /api/contaminantes` y `GET /api/mediciones` están disponibles para todos los
roles autenticados; ADMIN y TECNICO pueden crear y editar mediante `POST /api/mediciones`
y `PUT /api/mediciones/{id}`. Solo ADMIN puede borrar con `DELETE /api/mediciones/{id}`.
También se puede consultar `GET /api/mediciones/{id}`. Los filtros `estacionId`,
`contaminanteId`, `desde` y `hasta` pueden combinarse; las fechas se envían como
instantes ISO 8601 con zona, por ejemplo `2026-01-01T12:00:00Z`, y los límites son
inclusivos. El navegador muestra la hora local y la convierte a UTC al enviar.
La base guarda UTC en `fecha_hora`; se toleran hasta cinco minutos futuros. Una
nueva medición requiere estación activa y su registrador procede de la sesión.
La edición conserva el registrador original.

Importar datos permite a ADMIN y TECNICO cargar estaciones y mediciones mediante
`POST /api/importaciones/estaciones/csv` y `POST /api/importaciones/mediciones/csv`,
respectivamente. Cada solicitud usa `multipart/form-data` con la parte `archivo`.
Se exige extensión `.csv`, contenido UTF-8 (con BOM opcional), hasta 512 KiB y
10.000 registros de datos. Se admiten campos entre comillas, comas y saltos de
línea dentro de campos. La cabecera no cuenta como registro:

```csv
codigo,nombre,latitud,longitud,elevacion
EST01,Estación Centro,19.43,-99.13,2240
```

La columna `elevacion` puede omitirse. Los códigos de estación son únicos y no
se sobrescriben. El formato de mediciones es:

```csv
estacion_codigo,contaminante_codigo,valor,fecha_hora
EST01,PM2_5,12.3,2025-01-01T12:00:00Z
```

Las mediciones requieren estación activa, contaminante existente, valor finito
y fecha ISO 8601 con zona, convertida a UTC. Se aplican las mismas restricciones
de los formularios existentes. Primero se validan todos los registros; después
se guardan los válidos y se informa cada error de las filas rechazadas. La
respuesta contiene `totalFilas`, `importadas`, `rechazadas` y `errores`
(`fila`, `campo`, `mensaje`). La numeración es por registro CSV lógico: cabecera
1, primera fila de datos 2, incluso si un campo contiene saltos de línea.
Un archivo vacío, estructura inválida o límite excedido se rechaza completo.
Los cambios válidos se guardan en una única transacción; ante un error inesperado
o un conflicto concurrente se revierte la importación completa.
`ImportacionPostgresTest` usa PostgreSQL y revierte sus datos de prueba; actívala
con `IMPORTACIONES_INTEGRATION_TEST=true` y la configuración del backend.

También se admiten `POST /api/importaciones/estaciones/excel` y
`POST /api/importaciones/mediciones/excel`, con la misma parte `archivo`, permisos,
columnas y validaciones que CSV. El libro debe ser XLSX sin macros; se lee solo
la primera hoja, con la cabecera en la primera fila. Las filas completamente
vacías se omiten y los errores indican el número físico de fila de Excel.
Las celdas numéricas con formato de fecha se interpretan en UTC; las fechas
escritas como texto deben incluir zona horaria. No se evalúan ni aceptan fórmulas.
El límite de 512 KiB y 10.000 filas se aplica también a Excel, además de un
máximo de 16 MiB descomprimidos y 512 entradas ZIP para proteger el procesamiento.

`POST /api/importaciones/zonas/geojson` acepta `Feature` o `FeatureCollection`
en un archivo `.geojson` o `.json` UTF-8. Cada feature requiere
`properties.nombre` y una geometría `Polygon` de coordenadas `[longitud, latitud]`;
`properties.descripcion` es opcional. Se usa SRID 4326 y se rechazan CRS explícitos,
geometrías no válidas y nombres idénticos tras quitar espacios exteriores, tanto
frente a zonas existentes como dentro del archivo. Los errores identifican el
número de feature, comenzando en 1. Se aplican los mismos límites de tamaño y
10.000 elementos y se guardan únicamente los válidos en una transacción.
Pendiente técnico no bloqueante: la comprobación de nombres no crea una restricción
de unicidad en la base; creaciones simultáneas desde otros módulos pueden introducir
duplicados.
`ImportacionExcelGeojsonPostgresTest` se activa con
`IMPORTACIONES_INTEGRATION_TEST=true` y revierte sus datos de prueba.
Pendiente técnico no bloqueante: medir rendimiento con archivos y volúmenes reales.

La prueba opcional `MedicionPostgresTest` ejecuta filtros contra PostgreSQL real
y revierte sus datos de prueba. Para incluirla en `mvn test`, define
`MEDICIONES_INTEGRATION_TEST=true` y configura las variables de conexión y JWT
como para el backend.

Meteorología ofrece `GET /api/meteorologia`, `GET /api/meteorologia/{id}`,
`POST /api/meteorologia`, `PUT /api/meteorologia/{id}` y `DELETE /api/meteorologia/{id}`.
Todos los roles autenticados pueden consultar; ADMIN y TECNICO pueden crear y editar;
solo ADMIN elimina físicamente. Los filtros `estacionId`, `desde` y `hasta` son
combinables e inclusivos. Las fechas siguen la convención UTC de mediciones y la
tolerancia de cinco minutos. Temperatura (°C), velocidad (m/s) y dirección (grados)
son opcionales individualmente, pero se requiere al menos una; la velocidad debe ser
no negativa y la dirección debe estar entre 0 y 360 inclusive. Las estaciones deben
estar activas al crear. La tabla no registra el usuario de la observación.
La prueba opcional `ObservacionMeteorologicaPostgresTest` usa PostgreSQL real
y revierte sus datos; actívala con `METEOROLOGIA_INTEGRATION_TEST=true` y las
variables de conexión y JWT del backend.

Mapa muestra las estaciones activas e inactivas de `GET /api/mapa/estaciones`,
accesible a todos los roles autenticados. Incluye la última medición y observación
por estación, ordenadas por fecha y, en caso de empate, por ID ascendente. Los
marcadores representan el estado de la estación, no el riesgo ambiental. El mapa
utiliza teselas externas de OpenStreetMap y permite superponer estimaciones IDW
y Kriging, diferenciadas de las mediciones reales.
La prueba opcional `MapaPostgresTest` verifica el resumen contra PostgreSQL y
revierte sus datos; actívala con `MAPA_INTEGRATION_TEST=true` y las variables de
conexión y JWT del backend.

Los botones Exportar PNG y Exportar PDF capturan la vista y las capas visibles
del mapa 2D, con atribución, leyendas y metadata de interpolación cuando exista.
La exportación se realiza en el navegador; requiere que las teselas estén
cargadas y que su proveedor permita CORS. Si no pueden capturarse se muestra
un error y no se genera un archivo incompleto.

Medición orientativa en navegador de desarrollo, mapa de 592 × 300 píxeles y
teselas en caché: mapa simple, PNG 257 ms/683 kB y PDF 463 ms/1.029 kB;
con IDW y Kriging, PNG 412 ms/712 kB y PDF 482 ms/1.613 kB. Los tiempos y
tamaños dependen del navegador, la vista y las capas.

Correlación consulta `GET /api/analisis/correlacion` con contaminante, variable
(`TEMPERATURA` o `VELOCIDAD_VIENTO`), fechas UTC y estación opcional. Para cada
estación y hora UTC se promedian por separado las mediciones y observaciones
dentro del intervalo inclusivo y se emparejan solo los buckets coincidentes.
Se requieren al menos tres pares y variación en ambas series; de otro modo se
responde 422. Se calcula Pearson y la desviación estándar muestral. La intensidad
según |r| es muy débil (<0,20), débil (<0,40), moderada (<0,60), fuerte (<0,80)
o muy fuerte. La dirección del viento se muestra como media circular de contexto,
no como variable de Pearson. Correlación no implica causalidad.
El análisis usa dos consultas SQL, o tres al filtrar estación, además de la
consulta de autenticación; la agregación y el emparejamiento se hacen en PostgreSQL.

Umbrales permite consultar `GET /api/umbrales` (filtro opcional `contaminanteId`)
y `GET /api/umbrales/{id}`. Solo ADMIN configura con `POST /api/umbrales`,
`PUT /api/umbrales/{id}` y `DELETE /api/umbrales/{id}`. Los rangos incluyen
`valorDesde` y excluyen `valorHasta`; un límite superior nulo no tiene máximo.
No se aceptan rangos solapados para un mismo contaminante. No se proporcionan
umbrales oficiales: los niveles y colores son configuración del administrador.
Las mediciones sin rango aplicable aparecen como «Sin clasificación».

Zonas de estudio permite consultar `GET /api/zonas`, `GET /api/zonas/{id}`,
`GET /api/zonas/{id}/estaciones` y `GET /api/zonas/{id}/estaciones-dentro`.
ADMIN y TECNICO pueden crear (`POST /api/zonas`) y editar (`PUT /api/zonas/{id}`);
solo ADMIN elimina (`DELETE /api/zonas/{id}`). Una zona con estaciones o capas
de terreno asociadas no se puede eliminar. La geometría se envía en el campo
`geometria` como GeoJSON `Polygon`, con coordenadas `[longitud, latitud]`, anillos
cerrados y SRID 4326. El mapa permite dibujar y editar el polígono con Leaflet Draw.
Una estación puede tener `zonaId` nulo o asociarse desde su formulario; la
asociación no se modifica automáticamente. La consulta espacial usa `ST_Covers`,
por lo que incluye puntos en el borde, independientemente de su asociación.
La prueba opcional `ZonaPostgresTest` usa PostgreSQL/PostGIS y revierte sus datos;
actívala con `ZONAS_INTEGRATION_TEST=true` y la configuración del backend.

`GET /api/interpolacion/idw` requiere autenticación y acepta `zonaId`,
`contaminanteId`, `desde` y `hasta` (instantes UTC inclusivos); `potencia`
(1–5, por defecto 2) y `resolucion` (10–80, por defecto 30) son opcionales.
Cada estación espacialmente cubierta por la zona aporta el promedio de sus
mediciones del periodo; estaciones con coordenadas idénticas se combinan con
el promedio de sus valores representativos. Se requieren al menos tres
ubicaciones no colineales. La distancia IDW usa Haversine en metros; el área
de cálculo se recorta a la intersección de la zona y la envolvente convexa.
La cuadrícula muestra estimaciones del periodo, no mediciones directas ni
resultados persistidos. Los colores utilizan los umbrales configurados y gris
para valores sin clasificación. La prueba `IdwPostgresTest` usa PostgreSQL y
revierte sus datos; actívala con `IDW_INTEGRATION_TEST=true`.
Pendiente técnico no bloqueante: validar el rendimiento con volúmenes reales
de estaciones y mediciones.

`GET /api/interpolacion/kriging` usa los mismos filtros obligatorios, datos,
distancias Haversine y cobertura espacial que IDW. Admite `resolucion` entre
10 y 80 (30 por defecto) y `modeloVariograma` `ESFERICO` (por defecto),
`EXPONENCIAL` o `GAUSSIANO`. Para limitar el costo cúbico del sistema, admite
hasta 100 ubicaciones distintas; no trunca estaciones. Se requieren al menos
tres ubicaciones no colineales y se rechazan separaciones inferiores a 1 cm.
Kriging combina `-0.0` y `0.0` como la misma coordenada antes de promediar
estaciones; IDW conserva su tratamiento histórico de esos valores.
El variograma experimental usa semivarianzas de pares agrupadas por distancia
en hasta ocho grupos de igual número de pares. Se ajustan nugget y contribución
estructural no negativos por mínimos cuadrados ponderados por número de pares;
el rango se busca en 81 valores entre 0,25 y 2 veces la distancia máxima.
En los modelos exponencial y gaussiano el rango es el alcance práctico
(aproximadamente 95 % de la contribución). El sill informado es la suma del
nugget y la contribución estructural. Un ajuste o sistema inestable devuelve
422. Los datos constantes, con una diferencia máxima no superior a
`1e-12 * max(1, |mínimo|, |máximo|)`, producen una superficie igual al primer
valor y varianza cero; en este caso se informan nugget, sill y range como cero,
sin ajuste.
El sistema ordinario se resuelve por LU y se verifica su condición por SVD.
La varianza negativa se limita a cero solamente dentro de una tolerancia de
`1e-9 * sill`; fuera de ella se rechaza el cálculo. La varianza depende del
modelo ajustado y no sustituye una validación estadística con datos reales.
La prueba `KrigingPostgresTest` revierte sus datos y se activa con
`KRIGING_INTEGRATION_TEST=true`.

`GET /api/analisis/mediciones` exige `contaminanteId` y acepta `desde` y `hasta`
como instantes UTC inclusivos. Devuelve puntos con el código del contaminante y
estadísticas del conjunto completo;
si supera 5000 mediciones, solicita reducir el período sin truncar resultados.
La capa de calor muestra puntos en ubicaciones medidas, no interpolación espacial;
puntos de una misma estación pueden superponerse. El gris indica ausencia de
clasificación, no un nivel de riesgo. `UmbralAnalisisPostgresTest` usa PostgreSQL y
revierte sus datos; actívala con `FASE6_INTEGRATION_TEST=true` y las variables de
conexión y JWT del backend.

Temporal permite consultar `GET /api/analisis/temporal` con `contaminanteId`,
`desde`, `hasta` y `agrupacion` (`DIA`, `SEMANA`, `MES` o `ANIO`), y
`estacionId` opcional. Los límites son inclusivos y se envían como instantes
ISO 8601 con zona. Los intervalos son calendarios UTC; la semana comienza el
lunes. Solo se devuelven intervalos con mediciones. Cada promedio se clasifica
con los umbrales configurados; el promedio general pondera todas las mediciones.
`GET /api/analisis/comparacion` recibe `contaminanteId`, `periodoADesde`,
`periodoAHasta`, `periodoBDesde`, `periodoBHasta` y `estacionId` opcional.
La diferencia es promedio B menos promedio A, y la variación porcentual es
esa diferencia dividida entre el promedio A por 100. Si un periodo está vacío,
sus estadísticas y la comparación son nulas (cantidad cero); si el promedio A
es cero, la variación es nula. Ambos endpoints requieren autenticación y están
disponibles para todos los roles. La prueba `TemporalPostgresTest` se ejecuta
con `TEMPORAL_INTEGRATION_TEST=true` y revierte sus datos de PostgreSQL.
Pendientes técnicos no bloqueantes: validar el rendimiento del análisis temporal
con volúmenes reales y evaluar un límite razonable de puntos de serie, tomando
1.000 como referencia inicial.

Reportes ofrece `GET /api/reportes/calidad-aire` y
`GET /api/reportes/calidad-aire.csv` para todos los roles autenticados. Ambos
requieren `contaminanteId`, `desde` y `hasta`; `estacionId` es opcional.
Las fechas son instantes UTC inclusivos. El resumen incluye únicamente
estaciones con mediciones. La serie se agrupa automáticamente por día hasta
31 días, semana hasta 180, mes hasta 730 y año para rangos mayores; las semanas
comienzan el lunes UTC. El detalle JSON acepta `page` (desde 0) y `size`
(por defecto 50, máximo 200). Si no hay datos, las estadísticas son nulas y
la cantidad es cero.

El CSV UTF-8 contiene el detalle completo hasta 50.000 mediciones; si supera
ese límite se rechaza la exportación sin truncar. El CSV vacío contiene solo
los encabezados. Se entrecomillan los campos de texto y se antepone un apóstrofo
a los que comienzan con `=`, `+`, `-` o `@` (incluso tras espacios iniciales)
para reducir la inyección de fórmulas en hojas de cálculo. La prueba
`ReportePostgresTest` usa PostgreSQL y revierte sus datos; actívala con
`REPORTES_INTEGRATION_TEST=true` y la configuración del backend.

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
