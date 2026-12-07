package com.monitoreo.aire.reportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "REPORTES_INTEGRATION_TEST", matches = "true")
class ReportePostgresTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired ReporteService service;
    private static final Instant DESDE = Instant.parse("2025-01-01T00:00:00Z");
    private static final Instant HASTA = Instant.parse("2025-01-03T00:00:00Z");

    @Test
    void resumeFiltraPaginaYExporta() {
        String s = UUID.randomUUID().toString().substring(0, 8);
        int c = contaminante("R" + s);
        int otro = contaminante("X" + s);
        int a = estacion("A" + s, "=Estación, \"uno\"");
        int b = estacion("B" + s, "Segunda");
        for (double v : new double[] {10, 20, 30}) medicion(a, c, v, "2025-01-01 12:00:00");
        medicion(b, c, 40, "2025-01-02 12:00:00");
        medicion(b, c, 50, "2025-01-02 13:00:00");
        medicion(a, otro, 99, "2025-01-01 12:00:00");
        jdbc.update("INSERT INTO umbral_contaminacion(contaminante_id,nivel,valor_desde,valor_hasta,color_hex) VALUES (?,'Nivel',0,35,'#123456')", c);

        var r = service.consultar(c, null, DESDE, HASTA, 0, 2);
        assertThat(r.metadata().cantidadMediciones()).isEqualTo(5);
        assertThat(r.metadata().cantidadEstaciones()).isEqualTo(2);
        assertThat(r.resumen().minimo()).isEqualTo(10);
        assertThat(r.resumen().maximo()).isEqualTo(50);
        assertThat(r.resumen().promedio()).isEqualByComparingTo("30");
        assertThat(r.resumen().primeraMedicion()).isEqualTo(Instant.parse("2025-01-01T12:00:00Z"));
        assertThat(r.resumen().ultimaMedicion()).isEqualTo(Instant.parse("2025-01-02T13:00:00Z"));
        assertThat(r.resumen().clasificacion()).isEqualTo("Nivel");
        assertThat(r.porEstacion()).hasSize(2);
        assertThat(r.porEstacion().get(0).promedio()).isEqualByComparingTo("45");
        assertThat(r.porEstacion().get(0).clasificacion()).isEqualTo("Sin clasificación");
        assertThat(r.porEstacion().get(1).promedio()).isEqualByComparingTo("20");
        assertThat(r.detalle().totalElements()).isEqualTo(5);
        assertThat(r.detalle().totalPages()).isEqualTo(3);
        assertThat(r.detalle().mediciones()).hasSize(2);
        assertThat(service.consultar(c, null, DESDE, HASTA, 2, 2).detalle().mediciones()).hasSize(1);
        assertThat(service.consultar(c, a, DESDE, HASTA, 0, 50).resumen().promedio()).isEqualByComparingTo("20");
        assertThat(service.consultar(otro, null, DESDE, HASTA, 0, 50).resumen().clasificacion()).isEqualTo("Sin clasificación");
        assertThat(r.agrupacionUtilizada()).isEqualTo("DIA");
        assertThat(r.serie()).hasSize(2);
        assertThat(service.consultar(c, null, DESDE, DESDE.plusSeconds(32L * 86400), 0, 50).agrupacionUtilizada()).isEqualTo("SEMANA");
        assertThat(service.consultar(c, null, DESDE, DESDE.plusSeconds(181L * 86400), 0, 50).agrupacionUtilizada()).isEqualTo("MES");
        assertThat(service.consultar(c, null, DESDE, DESDE.plusSeconds(731L * 86400), 0, 50).agrupacionUtilizada()).isEqualTo("ANIO");
        var vacio = service.consultar(c, a, Instant.parse("2030-01-01T00:00:00Z"), Instant.parse("2030-01-02T00:00:00Z"), 0, 50);
        assertThat(vacio.resumen().cantidad()).isZero();
        assertThat(vacio.resumen().promedio()).isNull();
        assertThat(vacio.resumen().primeraMedicion()).isNull();
        assertThat(vacio.detalle().totalPages()).isZero();
        assertThat(vacio.serie()).isEmpty();
        var csv = service.csv(c, a, DESDE, HASTA);
        assertThat(csv.contenido()).startsWith("fecha_hora_utc,estacion_codigo,estacion_nombre,contaminante,valor,unidad,clasificacion\r\n");
        assertThat(csv.contenido()).contains("\"'=Estación, \"\"uno\"\"\"");
        assertThat(csv.contenido()).contains("\"Nivel\"").doesNotContain("Segunda");
        assertThat(csv.contenido().lines()).hasSize(4);
        assertThat(service.csv(c, a, Instant.parse("2030-01-01T00:00:00Z"), Instant.parse("2030-01-02T00:00:00Z")).contenido().lines()).hasSize(1);
        for (String prefijo : new String[] {"=", "+", "-", "@"}) assertThat(ReporteService.celda(" \t" + prefijo + "texto")).startsWith("\"'");
        assertThat(ReporteService.celda("línea 1\nlínea 2")).isEqualTo("\"línea 1\nlínea 2\"");
        error(HttpStatus.BAD_REQUEST, () -> service.consultar(c, null, HASTA, DESDE, 0, 50));
        error(HttpStatus.BAD_REQUEST, () -> service.consultar(c, null, DESDE, HASTA, -1, 50));
        error(HttpStatus.BAD_REQUEST, () -> service.consultar(c, null, DESDE, HASTA, 0, 0));
        error(HttpStatus.BAD_REQUEST, () -> service.consultar(c, null, DESDE, HASTA, 0, 201));
        error(HttpStatus.NOT_FOUND, () -> service.consultar(Integer.MAX_VALUE, null, DESDE, HASTA, 0, 50));
        error(HttpStatus.NOT_FOUND, () -> service.consultar(c, Integer.MAX_VALUE, DESDE, HASTA, 0, 50));
    }

    @Test
    void rechazaCsvSobreLimiteSinTruncar() {
        String s = UUID.randomUUID().toString().substring(0, 8);
        int c = contaminante("R" + s);
        int a = estacion("A" + s, "Temporal");
        jdbc.update("INSERT INTO medicion(estacion_id,contaminante_id,valor,fecha_hora) SELECT ?,?,10,'2025-01-01 12:00:00'::timestamp FROM generate_series(1,50001)", a, c);
        assertThatThrownBy(() -> service.csv(c, a, DESDE, HASTA)).isInstanceOf(LimiteCsvException.class);
        jdbc.update("DELETE FROM medicion WHERE id=(SELECT min(id) FROM medicion WHERE estacion_id=? AND contaminante_id=?)", a, c);
        assertThat(service.csv(c, a, DESDE, HASTA).contenido().lines().count()).isEqualTo(50001);
    }

    private void error(HttpStatus status, Runnable op) {
        assertThatThrownBy(op::run).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(status));
    }
    private int contaminante(String codigo) {
        return jdbc.queryForObject("INSERT INTO contaminante(codigo,nombre,unidad,valor_min,valor_max) VALUES (?,'Prueba','u',0,100) RETURNING id", Integer.class, codigo);
    }
    private int estacion(String codigo, String nombre) {
        return jdbc.queryForObject("INSERT INTO estacion(codigo,nombre,ubicacion) VALUES (?,?,ST_SetSRID(ST_MakePoint(-99,19),4326)) RETURNING id", Integer.class, codigo, nombre);
    }
    private void medicion(int estacion, int contaminante, double valor, String fecha) {
        jdbc.update("INSERT INTO medicion(estacion_id,contaminante_id,valor,fecha_hora) VALUES (?,?,?,?::timestamp)", estacion, contaminante, valor, fecha);
    }
}
