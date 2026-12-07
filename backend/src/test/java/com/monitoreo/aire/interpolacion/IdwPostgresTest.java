package com.monitoreo.aire.interpolacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import java.time.Instant;
import java.util.List;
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
@EnabledIfEnvironmentVariable(named = "IDW_INTEGRATION_TEST", matches = "true")
class IdwPostgresTest {
    @Autowired IdwService idw;
    @Autowired JdbcTemplate jdbc;
    final Instant desde = Instant.parse("2025-01-01T00:00:00Z");
    final Instant hasta = Instant.parse("2025-12-31T23:59:59Z");

    @Test
    void agrupaEstacionesRecortaCoberturaYClasifica() {
        String s = UUID.randomUUID().toString().substring(0, 8);
        int zona = jdbc.queryForObject("INSERT INTO zona_estudio(nombre,poligono) VALUES (?,ST_GeomFromText('POLYGON((0 0,2 0,2 2,0 2,0 0))',4326)) RETURNING id", Integer.class, "IDW " + s);
        int contaminante = jdbc.queryForObject("SELECT id FROM contaminante WHERE codigo='PM2_5'", Integer.class);
        int a = estacion("A" + s, 0, 0, null);
        int b = estacion("B" + s, 2, 0, null);
        int c = estacion("C" + s, 0, 2, null);
        int duplicada = estacion("D" + s, 0, 0, null);
        int fuera = estacion("F" + s, 3, 0, zona);
        estacion("S" + s, 1, 1, zona);
        medicion(a, contaminante, 10); medicion(a, contaminante, 30);
        medicion(b, contaminante, 30); medicion(c, contaminante, 40);
        medicion(duplicada, contaminante, 40); medicion(fuera, contaminante, 100);
        jdbc.update("INSERT INTO umbral_contaminacion(contaminante_id,nivel,valor_desde,valor_hasta,color_hex) VALUES (?,'IDW test',0,100,'#123456')", contaminante);
        var r = idw.consultar(zona, contaminante, desde, hasta, 2, 10);
        assertThat(r.tipo()).isEqualTo("ESTIMADO_IDW");
        assertThat(r.stations()).hasSize(4);
        assertThat(r.stations()).extracting(IdwDtos.Estacion::estacionId).containsExactly(a, b, c, duplicada);
        assertThat(r.stations().get(0).valorRepresentativo()).isEqualTo(20);
        var primera = r.grid().get(0);
        double esperado = IdwService.estimar(primera.latitud(), primera.longitud(), List.of(
                new IdwService.Punto(0, 0, 30), new IdwService.Punto(0, 2, 30),
                new IdwService.Punto(2, 0, 40)), 2);
        assertThat(primera.valorEstimado()).isCloseTo(esperado, org.assertj.core.data.Offset.offset(1e-10));
        assertThat(r.grid()).isNotEmpty().allSatisfy(p -> {
            assertThat(p.clasificacion()).isEqualTo("IDW test");
            assertThat(p.colorHex()).isEqualTo("#123456");
            assertThat(p.longitud() + p.latitud()).isLessThanOrEqualTo(2.000000001);
        });
        assertThat(r.metadata().estacionesUtilizadas()).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT ST_IsValid(poligono) AND ST_SRID(poligono)=4326 FROM zona_estudio WHERE id=?", Boolean.class, zona)).isTrue();
        jdbc.update("DELETE FROM umbral_contaminacion WHERE nivel='IDW test' AND contaminante_id=?", contaminante);
        assertThat(idw.consultar(zona, contaminante, desde, hasta, 3, 10).grid())
                .allSatisfy(p -> { assertThat(p.clasificacion()).isEqualTo("Sin clasificación"); assertThat(p.colorHex()).isEqualTo("#666666"); });
    }

    @Test
    void conservaElTratamientoHistoricoDeCerosConSigno() {
        String s = UUID.randomUUID().toString().substring(0, 8);
        int zona = jdbc.queryForObject("INSERT INTO zona_estudio(nombre,poligono) VALUES (?,ST_GeomFromText('POLYGON((0 0,2 0,2 2,0 2,0 0))',4326)) RETURNING id", Integer.class, "IDW ceros " + s);
        int contaminante = jdbc.queryForObject("SELECT id FROM contaminante WHERE codigo='PM2_5'", Integer.class);
        int positivo = estacion("P" + s, 0.0, 0, null);
        int negativo = estacion("N" + s, -0.0, 0, null);
        int este = estacion("E" + s, 2, 0, null);
        int norte = estacion("N2" + s, 0, 2, null);
        medicion(positivo, contaminante, 10); medicion(negativo, contaminante, 30);
        medicion(este, contaminante, 40); medicion(norte, contaminante, 70);

        var resultado = idw.consultar(zona, contaminante, desde, hasta, 2, 10);
        assertThat(Double.doubleToRawLongBits(resultado.stations().get(0).longitud()))
                .isEqualTo(Double.doubleToRawLongBits(0.0));
        assertThat(Double.doubleToRawLongBits(resultado.stations().get(1).longitud()))
                .isEqualTo(Double.doubleToRawLongBits(-0.0));
        var celda = resultado.grid().get(0);
        double anterior = IdwService.estimar(celda.latitud(), celda.longitud(), List.of(
                new IdwService.Punto(0, 0.0, 10), new IdwService.Punto(0, -0.0, 30),
                new IdwService.Punto(0, 2, 40), new IdwService.Punto(2, 0, 70)), 2);
        double normalizado = IdwService.estimar(celda.latitud(), celda.longitud(), List.of(
                new IdwService.Punto(0, 0, 20), new IdwService.Punto(0, 2, 40),
                new IdwService.Punto(2, 0, 70)), 2);
        assertThat(celda.valorEstimado()).isCloseTo(anterior, org.assertj.core.data.Offset.offset(1e-10));
        assertThat(Math.abs(anterior - normalizado)).isGreaterThan(1e-3);
    }

    @Test
    void validaParametrosEntidadesYCoberturaInsuficiente() {
        String s = UUID.randomUUID().toString().substring(0, 8);
        int zona = jdbc.queryForObject("INSERT INTO zona_estudio(nombre,poligono) VALUES (?,ST_GeomFromText('POLYGON((0 0,3 0,3 3,0 3,0 0))',4326)) RETURNING id", Integer.class, "IDW " + s);
        int contaminante = jdbc.queryForObject("SELECT id FROM contaminante WHERE codigo='PM2_5'", Integer.class);
        for (double p : new double[] {0.9, 5.1, Double.NaN}) error(HttpStatus.BAD_REQUEST, () -> idw.consultar(zona, contaminante, desde, hasta, p, 10));
        for (int n : new int[] {9, 81}) error(HttpStatus.BAD_REQUEST, () -> idw.consultar(zona, contaminante, desde, hasta, 2, n));
        error(HttpStatus.BAD_REQUEST, () -> idw.consultar(zona, contaminante, hasta, desde, 2, 10));
        error(HttpStatus.NOT_FOUND, () -> idw.consultar(Integer.MAX_VALUE, contaminante, desde, hasta, 2, 10));
        error(HttpStatus.NOT_FOUND, () -> idw.consultar(zona, Integer.MAX_VALUE, desde, hasta, 2, 10));
        error(HttpStatus.UNPROCESSABLE_ENTITY, () -> idw.consultar(zona, contaminante, desde, hasta, 2, 10));
        for (int i = 0; i < 3; i++) medicion(estacion("L" + i + s, i, 1, null), contaminante, 10 + i);
        error(HttpStatus.UNPROCESSABLE_ENTITY, () -> idw.consultar(zona, contaminante, desde, hasta, 2, 10));
    }

    private void error(HttpStatus status, Runnable op) {
        assertThatThrownBy(op::run).isInstanceOfSatisfying(ResponseStatusException.class,
                ex -> assertThat(ex.getStatusCode()).isEqualTo(status));
    }

    private int estacion(String codigo, double lon, double lat, Integer zona) {
        return jdbc.queryForObject("INSERT INTO estacion(codigo,nombre,ubicacion,zona_id) VALUES (?, ?, ST_SetSRID(ST_MakePoint(?,?),4326), ?) RETURNING id", Integer.class, codigo, codigo, lon, lat, zona);
    }

    private void medicion(int estacion, int contaminante, double valor) {
        jdbc.update("INSERT INTO medicion(estacion_id,contaminante_id,valor,fecha_hora) VALUES (?,?,?,'2025-06-01 12:00:00')", estacion, contaminante, valor);
    }
}
