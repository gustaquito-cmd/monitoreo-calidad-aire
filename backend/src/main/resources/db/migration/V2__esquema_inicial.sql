-- Seguridad (RF-10)
CREATE TABLE rol (
    id      SERIAL PRIMARY KEY,
    nombre  VARCHAR(50) NOT NULL UNIQUE
);

CREATE TABLE usuario (
    id          SERIAL PRIMARY KEY,
    nombre      VARCHAR(100) NOT NULL,
    email       VARCHAR(150) NOT NULL UNIQUE,
    password    VARCHAR(255) NOT NULL,
    rol_id      INT NOT NULL REFERENCES rol(id),
    activo      BOOLEAN NOT NULL DEFAULT TRUE,
    creado_en   TIMESTAMP NOT NULL DEFAULT now()
);

-- Geografía (RF-01)
CREATE TABLE zona_estudio (
    id           SERIAL PRIMARY KEY,
    nombre       VARCHAR(150) NOT NULL,
    descripcion  TEXT,
    poligono     GEOMETRY(Polygon, 4326) NOT NULL
);
CREATE INDEX idx_zona_poligono ON zona_estudio USING GIST (poligono);

-- Estaciones (RF-03)
CREATE TABLE estacion (
    id             SERIAL PRIMARY KEY,
    codigo         VARCHAR(30) NOT NULL UNIQUE,
    nombre         VARCHAR(150) NOT NULL,
    descripcion    TEXT,
    ubicacion      GEOMETRY(Point, 4326) NOT NULL,   -- lon/lat
    elevacion_msnm DOUBLE PRECISION,
    activa         BOOLEAN NOT NULL DEFAULT TRUE,
    zona_id        INT REFERENCES zona_estudio(id)
);
CREATE INDEX idx_estacion_ubicacion ON estacion USING GIST (ubicacion);

-- Contaminantes (RF-04)
CREATE TABLE contaminante (
    id          SERIAL PRIMARY KEY,
    codigo      VARCHAR(10) NOT NULL UNIQUE,   -- PM2_5, PM10, NO2, SO2, CO, O3
    nombre      VARCHAR(80) NOT NULL,
    unidad      VARCHAR(20) NOT NULL,          -- ug/m3, ppm
    valor_min   DOUBLE PRECISION NOT NULL DEFAULT 0,
    valor_max   DOUBLE PRECISION NOT NULL
);

CREATE TABLE medicion (
    id              BIGSERIAL PRIMARY KEY,
    estacion_id     INT NOT NULL REFERENCES estacion(id),
    contaminante_id INT NOT NULL REFERENCES contaminante(id),
    valor           DOUBLE PRECISION NOT NULL,
    fecha_hora      TIMESTAMP NOT NULL,
    registrado_por  INT REFERENCES usuario(id)
);
CREATE INDEX idx_medicion_busqueda ON medicion (estacion_id, contaminante_id, fecha_hora);

-- Meteorología (RF-05)
CREATE TABLE observacion_meteorologica (
    id                      BIGSERIAL PRIMARY KEY,
    estacion_id             INT NOT NULL REFERENCES estacion(id),
    temperatura_c           DOUBLE PRECISION,
    viento_velocidad_ms     DOUBLE PRECISION,
    viento_direccion_grados DOUBLE PRECISION CHECK (viento_direccion_grados BETWEEN 0 AND 360),
    fecha_hora              TIMESTAMP NOT NULL
);
CREATE INDEX idx_meteo_busqueda ON observacion_meteorologica (estacion_id, fecha_hora);

-- Umbrales configurables (RF-07.2)
CREATE TABLE umbral_contaminacion (
    id              SERIAL PRIMARY KEY,
    contaminante_id INT NOT NULL REFERENCES contaminante(id),
    nivel           VARCHAR(30) NOT NULL,
    valor_desde     DOUBLE PRECISION NOT NULL,
    valor_hasta     DOUBLE PRECISION,
    color_hex       VARCHAR(7) NOT NULL
);

-- Terreno 3D (RF-02)
CREATE TABLE capa_terreno (
    id          SERIAL PRIMARY KEY,
    nombre      VARCHAR(150) NOT NULL,
    archivo     VARCHAR(255) NOT NULL,         -- ruta del DEM
    zona_id     INT REFERENCES zona_estudio(id),
    creado_en   TIMESTAMP NOT NULL DEFAULT now()
);

-- Datos base
INSERT INTO rol (nombre) VALUES ('ADMINISTRADOR'), ('TECNICO'), ('ANALISTA'), ('CONSULTA');

INSERT INTO contaminante (codigo, nombre, unidad, valor_min, valor_max) VALUES
  ('PM2_5', 'Material particulado PM2.5', 'ug/m3', 0, 1000),
  ('PM10',  'Material particulado PM10',  'ug/m3', 0, 2000),
  ('NO2',   'Dioxido de nitrogeno',       'ppm',   0, 5),
  ('SO2',   'Dioxido de azufre',          'ppm',   0, 5),
  ('CO',    'Monoxido de carbono',        'ppm',   0, 100),
  ('O3',    'Ozono',                      'ppm',   0, 1);
