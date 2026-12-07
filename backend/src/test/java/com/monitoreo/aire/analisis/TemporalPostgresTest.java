package com.monitoreo.aire.analisis;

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
@EnabledIfEnvironmentVariable(named = "TEMPORAL_INTEGRATION_TEST", matches = "true")
class TemporalPostgresTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired TemporalService service;

    @Test
    void agrupaEnUtcFiltraYCalculaEstadisticas() {
        String s = UUID.randomUUID().toString().substring(0, 8);
        int contaminante = contaminante("T" + s);
        int otro = contaminante("U" + s);
        int estacion = estacion("A" + s);
        int otra = estacion("B" + s);
        for (double valor : new double[] {10, 20, 30}) medicion(estacion, contaminante, valor, "2024-12-30 12:00:00");
        medicion(estacion, contaminante, 30, "2025-01-02 01:00:00");
        medicion(estacion, contaminante, 40, "2025-02-01 01:00:00");
        medicion(otra, contaminante, 10, "2025-01-02 02:00:00");
        medicion(estacion, otro, 99, "2025-01-02 02:00:00");
        jdbc.update("INSERT INTO umbral_contaminacion(contaminante_id,nivel,valor_desde,valor_hasta,color_hex) VALUES (?,'Medio',0,50,'#123456')", contaminante);
        Instant desde = Instant.parse("2024-12-29T00:00:00Z");
        Instant hasta = Instant.parse("2025-02-28T23:59:59Z");

        var dia = service.temporal(contaminante, estacion, desde, hasta, "DIA");
        assertThat(dia.serie()).hasSize(3);
        assertThat(dia.metadata().cantidadTotal()).isEqualTo(5);
        assertThat(dia.metadata().minimo()).isEqualTo(10);
        assertThat(dia.metadata().maximo()).isEqualTo(40);
        assertThat(dia.metadata().promedio()).isEqualByComparingTo("26");
        var primero = dia.serie().get(0);
        assertThat(primero.inicioPeriodo()).isEqualTo(Instant.parse("2024-12-30T00:00:00Z"));
        assertThat(primero.cantidadMediciones()).isEqualTo(3);
        assertThat(primero.minimo()).isEqualTo(10);
        assertThat(primero.maximo()).isEqualTo(30);
        assertThat(primero.promedio()).isEqualByComparingTo("20");
        assertThat(primero.clasificacion()).isEqualTo("Medio");
        assertThat(primero.colorHex()).isEqualTo("#123456");
        var todas = service.temporal(contaminante, null, desde, hasta, "DIA");
        assertThat(todas.metadata().cantidadTotal()).isEqualTo(6);
        assertThat(todas.serie().get(1).promedio()).isEqualByComparingTo("20");
        var semana = service.temporal(contaminante, estacion, desde, hasta, "SEMANA");
        assertThat(semana.serie()).hasSize(2);
        assertThat(semana.serie().get(0).inicioPeriodo()).isEqualTo(Instant.parse("2024-12-30T00:00:00Z"));
        assertThat(semana.serie().get(0).cantidadMediciones()).isEqualTo(4);
        assertThat(service.temporal(contaminante, estacion, desde, hasta, "MES").serie()).hasSize(3);
        assertThat(service.temporal(contaminante, estacion, desde, hasta, "ANIO").serie()).hasSize(2);
        var vacia = service.temporal(otro, estacion, Instant.parse("2030-01-01T00:00:00Z"), Instant.parse("2030-01-02T00:00:00Z"), "DIA");
        assertThat(vacia.serie()).isEmpty();
        assertThat(vacia.metadata().cantidadTotal()).isZero();
        assertThat(vacia.metadata().promedio()).isNull();
        assertThat(service.temporal(otro, estacion, desde, hasta, "DIA").serie().get(0).clasificacion()).isEqualTo("Sin clasificación");
    }

    @Test
    void comparaPeriodosYValidaCasosVacios() {
        String s = UUID.randomUUID().toString().substring(0, 8);
        int contaminante = contaminante("T" + s);
        int estacion = estacion("A" + s);
        for (double valor : new double[] {10, 20, 30}) medicion(estacion, contaminante, valor, "2025-01-01 12:00:00");
        medicion(estacion, contaminante, 30, "2025-01-02 12:00:00");
        medicion(estacion, contaminante, 0, "2025-01-03 12:00:00");
        Instant a = Instant.parse("2025-01-01T00:00:00Z"), ah = Instant.parse("2025-01-01T23:59:59Z");
        Instant b = Instant.parse("2025-01-02T00:00:00Z"), bh = Instant.parse("2025-01-02T23:59:59Z");
        Instant z = Instant.parse("2025-01-03T00:00:00Z"), zh = Instant.parse("2025-01-03T23:59:59Z");
        Instant vacio = Instant.parse("2030-01-01T00:00:00Z");
        var comparacion = service.comparar(contaminante, estacion, a, ah, b, bh);
        assertThat(comparacion.periodoA().estadisticas().promedio()).isEqualByComparingTo("20");
        assertThat(comparacion.periodoB().estadisticas().promedio()).isEqualByComparingTo("30");
        assertThat(comparacion.diferenciaPromedio()).isEqualByComparingTo("10");
        assertThat(comparacion.variacionPorcentual()).isEqualByComparingTo("50");
        assertThat(service.comparar(contaminante, estacion, b, bh, a, ah).diferenciaPromedio()).isEqualByComparingTo("-10");
        assertThat(service.comparar(contaminante, estacion, z, zh, b, bh).variacionPorcentual()).isNull();
        assertThat(service.comparar(contaminante, estacion, vacio, vacio, b, bh).diferenciaPromedio()).isNull();
        assertThat(service.comparar(contaminante, estacion, a, ah, vacio, vacio).variacionPorcentual()).isNull();
        var ambos = service.comparar(contaminante, estacion, vacio, vacio, vacio, vacio);
        assertThat(ambos.periodoA().estadisticas().cantidad()).isZero();
        assertThat(ambos.periodoB().estadisticas().promedio()).isNull();
        error(HttpStatus.BAD_REQUEST, () -> service.temporal(contaminante, estacion, ah, a, "DIA"));
        error(HttpStatus.BAD_REQUEST, () -> service.temporal(contaminante, estacion, a, ah, "dia"));
        error(HttpStatus.BAD_REQUEST, () -> service.comparar(contaminante, estacion, ah, a, b, bh));
        error(HttpStatus.NOT_FOUND, () -> service.temporal(Integer.MAX_VALUE, estacion, a, ah, "DIA"));
        error(HttpStatus.NOT_FOUND, () -> service.temporal(contaminante, Integer.MAX_VALUE, a, ah, "DIA"));
    }

    private void error(HttpStatus status, Runnable op) {
        assertThatThrownBy(op::run).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(status));
    }

    private int contaminante(String codigo) {
        return jdbc.queryForObject("INSERT INTO contaminante(codigo,nombre,unidad,valor_min,valor_max) VALUES (?,'Temporal','u',0,100) RETURNING id", Integer.class, codigo);
    }

    private int estacion(String codigo) {
        return jdbc.queryForObject("INSERT INTO estacion(codigo,nombre,ubicacion) VALUES (?,'Temporal',ST_SetSRID(ST_MakePoint(-99,19),4326)) RETURNING id", Integer.class, codigo);
    }

    private void medicion(int estacion, int contaminante, double valor, String fecha) {
        jdbc.update("INSERT INTO medicion(estacion_id,contaminante_id,valor,fecha_hora) VALUES (?,?,?,?::timestamp)", estacion, contaminante, valor, fecha);
    }
}
