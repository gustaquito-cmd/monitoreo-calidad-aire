package com.monitoreo.aire.importaciones;

import static org.assertj.core.api.Assertions.*;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "IMPORTACIONES_INTEGRATION_TEST", matches = "true")
class ImportacionExcelGeojsonPostgresTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired ImportacionService service;
    @Autowired ImportacionGeojsonService geojson;
    String sufijo;
    int usuario;
    private static final String ANILLO = "[[[-99,19],[-98,19],[-98,20],[-99,19]]]";

    @BeforeEach
    void preparar() {
        sufijo = UUID.randomUUID().toString().substring(0, 8);
        usuario = jdbc.queryForObject("""
                INSERT INTO usuario (nombre,email,password,rol_id)
                VALUES ('Prueba importación', ?, 'solo-prueba', (SELECT id FROM rol WHERE nombre='TECNICO'))
                RETURNING id
                """, Integer.class, "excel-geo-" + sufijo + "@example.test");
    }

    @Test
    void excelEstacionesMezclaValidosInvalidosFormulasYFilasVacias() throws Exception {
        try (XSSFWorkbook libro = new XSSFWorkbook()) {
            var hoja = libro.createSheet();
            fila(hoja.createRow(0), "codigo", "nombre", "latitud", "longitud", "elevacion");
            fila(hoja.createRow(1), "E1" + sufijo, "Primera", 19, -99, 12);
            hoja.createRow(2);
            fila(hoja.createRow(3), "E2" + sufijo, "Segunda", -90, 180, "");
            fila(hoja.createRow(4), "E3" + sufijo, "Tercera", 90, -180, "");
            fila(hoja.createRow(5), "E4" + sufijo, "Fuera", 91, 0, "");
            Row formula = hoja.createRow(6);
            fila(formula, "E5" + sufijo, "Fórmula", 0, 0, "");
            formula.getCell(4).setCellFormula("1+1");
            var r = service.estacionesExcel(xlsx(libro));
            assertThat(r.totalFilas()).isEqualTo(5);
            assertThat(r.importadas()).isEqualTo(3);
            assertThat(r.rechazadas()).isEqualTo(2);
            assertThat(r.errores()).extracting(ImportacionDtos.ErrorFila::fila).contains(6L, 7L);
            assertThat(r.errores()).extracting(ImportacionDtos.ErrorFila::mensaje).contains("No se admiten fórmulas");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM estacion WHERE codigo IN (?,?,?,?,?)", Integer.class,
                    "E1" + sufijo, "E2" + sufijo, "E3" + sufijo, "E4" + sufijo, "E5" + sufijo)).isEqualTo(3);
        }
    }

    @Test
    void excelMedicionesUsaFechaNativaUtcYValidaReferencias() throws Exception {
        String codigo = "M" + sufijo;
        int estacion = jdbc.queryForObject("""
                INSERT INTO estacion (codigo,nombre,ubicacion)
                VALUES (?, 'Excel', ST_SetSRID(ST_MakePoint(-99,19),4326)) RETURNING id
                """, Integer.class, codigo);
        try (XSSFWorkbook libro = new XSSFWorkbook()) {
            var hoja = libro.createSheet();
            fila(hoja.createRow(0), "estacion_codigo", "contaminante_codigo", "valor", "fecha_hora");
            Row primera = hoja.createRow(1);
            fila(primera, codigo, "PM2_5", 1, "");
            primera.getCell(3).setCellValue(LocalDateTime.of(2025, 1, 1, 8, 0));
            var estilo = libro.createCellStyle();
            estilo.setDataFormat(libro.createDataFormat().getFormat("yyyy-mm-dd hh:mm:ss"));
            primera.getCell(3).setCellStyle(estilo);
            fila(hoja.createRow(2), codigo, "PM10", 2, "2025-01-01T10:00:00+02:00");
            fila(hoja.createRow(3), codigo, "PM2_5", 3, "2025-01-01T08:00:00Z");
            fila(hoja.createRow(4), "NO_EXISTE", "PM2_5", 4, "2025-01-01T08:00:00Z");
            fila(hoja.createRow(5), codigo, "NO_EXISTE", "NaN", "mala-fecha");
            var r = service.medicionesExcel(xlsx(libro), usuario);
            assertThat(r.totalFilas()).isEqualTo(5);
            assertThat(r.importadas()).isEqualTo(3);
            assertThat(r.rechazadas()).isEqualTo(2);
            assertThat(r.errores()).extracting(ImportacionDtos.ErrorFila::campo)
                    .contains("estacion_codigo", "contaminante_codigo", "valor", "fecha_hora");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM medicion WHERE estacion_id=?", Integer.class, estacion)).isEqualTo(3);
            assertThat(jdbc.queryForObject("SELECT fecha_hora::text FROM medicion WHERE estacion_id=? AND valor=1", String.class, estacion))
                    .isEqualTo("2025-01-01 08:00:00");
        }
    }

    @Test
    void excelRechazaArchivoInvalidoCabeceraVaciaYLimite() throws Exception {
        assertThatThrownBy(() -> service.estacionesExcel(new MockMultipartFile("archivo", "falso.xlsx", null, "texto".getBytes())))
                .isInstanceOf(ImportacionArchivoException.class);
        try (XSSFWorkbook libro = new XSSFWorkbook()) {
            libro.createSheet();
            assertThatThrownBy(() -> service.estacionesExcel(xlsx(libro))).hasMessageContaining("cabecera");
        }
        try (XSSFWorkbook libro = new XSSFWorkbook()) {
            fila(libro.createSheet().createRow(0), "codigo", "nombre");
            assertThatThrownBy(() -> service.estacionesExcel(xlsx(libro))).hasMessageContaining("columnas");
        }
        try (XSSFWorkbook libro = new XSSFWorkbook()) {
            var hoja = libro.createSheet();
            fila(hoja.createRow(0), "codigo", "nombre", "latitud", "longitud");
            for (int i = 1; i <= 10001; i++) fila(hoja.createRow(i), "x", "x", 0, 0);
            assertThatThrownBy(() -> service.estacionesExcel(xlsx(libro))).hasMessageContaining("10.000");
        }
    }

    @Test
    void geojsonImportaFeatureYRechazaNombreDuplicadoExacto() throws Exception {
        String nombre = "Zona " + sufijo;
        var r = geojson.importar(json(feature(nombre, ANILLO)));
        assertThat(r.totalFilas()).isEqualTo(1);
        assertThat(r.importadas()).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT ST_IsValid(poligono) AND ST_SRID(poligono)=4326
                AND ST_GeometryType(poligono)='ST_Polygon' FROM zona_estudio WHERE nombre=?
                """, Boolean.class, nombre)).isTrue();
        var duplicado = geojson.importar(json(feature(" " + nombre + " ", ANILLO)));
        assertThat(duplicado.rechazadas()).isEqualTo(1);
        assertThat(duplicado.errores().get(0).campo()).isEqualTo("nombre");
    }

    @Test
    void geojsonColeccionMixtaGuardaSoloTresEnPostgis() throws Exception {
        String a = "A" + sufijo, b = "B" + sufijo, c = "C" + sufijo;
        String sinNombre = "{\"type\":\"Feature\",\"properties\":{},\"geometry\":{\"type\":\"Polygon\",\"coordinates\":" + ANILLO + "}}";
        String invalida = feature("D" + sufijo, "[[[0,0],[1,1],[1,0],[0,1],[0,0]]]");
        String coleccion = "{\"type\":\"FeatureCollection\",\"features\":["
                + feature(a, ANILLO) + "," + feature(b, ANILLO) + "," + feature(c, ANILLO)
                + "," + sinNombre + "," + invalida + "]}";
        var r = geojson.importar(json(coleccion));
        assertThat(r.totalFilas()).isEqualTo(5);
        assertThat(r.importadas()).isEqualTo(3);
        assertThat(r.rechazadas()).isEqualTo(2);
        assertThat(r.errores()).extracting(ImportacionDtos.ErrorFila::fila).containsExactly(4L, 5L);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM zona_estudio WHERE nombre IN (?,?,?,?)", Integer.class,
                a, b, c, "D" + sufijo)).isEqualTo(3);
    }

    @Test
    void geojsonRechazaTiposCoordenadasYJsonInvalidos() throws Exception {
        assertThatThrownBy(() -> geojson.importar(json("{"))).hasMessageContaining("GeoJSON inválido");
        String multi = "{\"type\":\"Feature\",\"properties\":{\"nombre\":\"Multi\"},\"geometry\":{\"type\":\"MultiPolygon\",\"coordinates\":[]}}";
        var tipo = geojson.importar(json(multi));
        assertThat(tipo.rechazadas()).isEqualTo(1);
        assertThat(tipo.errores().get(0).campo()).isEqualTo("geometry");
        for (String coordenadas : new String[] {
                "[[[-181,0],[0,0],[0,1],[-181,0]]]",
                "[[[0,0],[1,0],[1,1],[0,1]]]",
                "[[[\"1\",0],[1,0],[1,1],[\"1\",0]]]"}) {
            assertThat(geojson.importar(json(feature("I" + sufijo, coordenadas))).rechazadas()).isEqualTo(1);
        }
        String duplicados = "{\"type\":\"FeatureCollection\",\"features\":[" + feature("Z" + sufijo, ANILLO)
                + "," + feature("Z" + sufijo, ANILLO) + "]}";
        var r = geojson.importar(json(duplicados));
        assertThat(r.importadas()).isEqualTo(1);
        assertThat(r.rechazadas()).isEqualTo(1);
    }

    private void fila(Row fila, Object... valores) {
        for (int i = 0; i < valores.length; i++) {
            var celda = fila.createCell(i);
            if (valores[i] instanceof Number n) celda.setCellValue(n.doubleValue());
            else celda.setCellValue((String) valores[i]);
        }
    }
    private MockMultipartFile xlsx(XSSFWorkbook libro) throws IOException {
        var salida = new ByteArrayOutputStream();
        libro.write(salida);
        return new MockMultipartFile("archivo", "datos.xlsx", "application/octet-stream", salida.toByteArray());
    }
    private MockMultipartFile json(String contenido) {
        return new MockMultipartFile("archivo", "zonas.geojson", "application/geo+json", contenido.getBytes(StandardCharsets.UTF_8));
    }
    private String feature(String nombre, String coordenadas) {
        return "{\"type\":\"Feature\",\"properties\":{\"nombre\":\"" + nombre + "\"},"
                + "\"geometry\":{\"type\":\"Polygon\",\"coordinates\":" + coordenadas + "}}";
    }
}
