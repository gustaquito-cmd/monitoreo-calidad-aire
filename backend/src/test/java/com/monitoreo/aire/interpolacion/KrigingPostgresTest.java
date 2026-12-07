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
@EnabledIfEnvironmentVariable(named = "KRIGING_INTEGRATION_TEST", matches = "true")
class KrigingPostgresTest {
    @Autowired KrigingService service;
    @Autowired JdbcTemplate jdbc;
    final Instant desde = Instant.parse("2025-01-01T00:00:00Z");
    final Instant hasta = Instant.parse("2025-12-31T23:59:59Z");

    @Test
    void combinaDuplicadosYUsaCoberturaYClasificacion() {
        String s = UUID.randomUUID().toString().substring(0, 8);
        int zona = zona(s);
        int contaminante = contaminante();
        int a = estacion("A" + s, 0, 0);
        int b = estacion("B" + s, 2, 0);
        int c = estacion("C" + s, 0, 2);
        int d = estacion("D" + s, -0.0, 0);
        int e = estacion("E" + s, 0.0, 0);
        int fuera = estacion("F" + s, 3, 0);
        medicion(a, contaminante, 10); medicion(b, contaminante, 20);
        medicion(c, contaminante, 40); medicion(d, contaminante, 30); medicion(e, contaminante, 20);
        medicion(fuera, contaminante, 99);
        jdbc.update("INSERT INTO umbral_contaminacion(contaminante_id,nivel,valor_desde,valor_hasta,color_hex) VALUES (?,'Kriging test',0,100,'#123456')", contaminante);
        for (String modelo : new String[] {"ESFERICO", "EXPONENCIAL", "GAUSSIANO"}) {
            var r = service.consultar(zona, contaminante, desde, hasta, 10, modelo);
            assertThat(r.tipo()).isEqualTo("ESTIMADO_KRIGING");
            assertThat(r.stations()).extracting(IdwDtos.Estacion::estacionId).containsExactly(a, b, c, d, e);
            assertThat(Double.doubleToRawLongBits(r.stations().get(3).longitud()))
                    .isEqualTo(Double.doubleToRawLongBits(-0.0));
            assertThat(r.metadata().estacionesUtilizadas()).isEqualTo(5);
            assertThat(r.metadata().celdasGeneradas()).isEqualTo(r.grid().size());
            var primera = r.grid().get(0);
            var esperado = new KrigingMatematica(List.of(new IdwService.Punto(0, 0, 20),
                    new IdwService.Punto(0, 2, 20), new IdwService.Punto(2, 0, 40)),
                    KrigingMatematica.Modelo.valueOf(modelo));
            assertThat(primera.valorEstimado()).isCloseTo(
                    esperado.estimar(primera.latitud(), primera.longitud()).valor(),
                    org.assertj.core.data.Offset.offset(1e-9));
            assertThat(r.grid()).isNotEmpty().allSatisfy(p -> {
                assertThat(p.valorEstimado()).isFinite();
                assertThat(p.varianzaKriging()).isFinite().isGreaterThanOrEqualTo(0);
                assertThat(p.clasificacion()).isEqualTo("Kriging test");
                assertThat(p.colorHex()).isEqualTo("#123456");
                assertThat(p.longitud() + p.latitud()).isLessThanOrEqualTo(2.000000001);
            });
        }
    }

    @Test
    void validaEntradaExistenciaYDatosInsuficientes() {
        int zona = zona(UUID.randomUUID().toString().substring(0, 8));
        int contaminante = contaminante();
        error(HttpStatus.BAD_REQUEST, () -> service.consultar(zona, contaminante, hasta, desde, 30, "ESFERICO"));
        error(HttpStatus.BAD_REQUEST, () -> service.consultar(zona, contaminante, desde, hasta, 81, "ESFERICO"));
        error(HttpStatus.BAD_REQUEST, () -> service.consultar(zona, contaminante, desde, hasta, 9, "ESFERICO"));
        error(HttpStatus.BAD_REQUEST, () -> service.consultar(zona, contaminante, desde, hasta, 30, "OTRO"));
        error(HttpStatus.NOT_FOUND, () -> service.consultar(Integer.MAX_VALUE, contaminante, desde, hasta, 30, "ESFERICO"));
        error(HttpStatus.NOT_FOUND, () -> service.consultar(zona, Integer.MAX_VALUE, desde, hasta, 30, "ESFERICO"));
        error(HttpStatus.UNPROCESSABLE_ENTITY, () -> service.consultar(zona, contaminante, desde, hasta, 30, "ESFERICO"));
        String s = UUID.randomUUID().toString().substring(0, 8);
        for (int i = 0; i < 3; i++) {
            medicion(estacion("L" + i + s, i, 1), contaminante, 10 + i);
            if (i < 2) error(HttpStatus.UNPROCESSABLE_ENTITY,
                    () -> service.consultar(zona, contaminante, desde, hasta, 30, "ESFERICO"));
        }
        error(HttpStatus.UNPROCESSABLE_ENTITY, () -> service.consultar(zona, contaminante, desde, hasta, 30, "ESFERICO"));
    }

    private void error(HttpStatus status, Runnable op) {
        assertThatThrownBy(op::run).isInstanceOfSatisfying(ResponseStatusException.class,
                ex -> assertThat(ex.getStatusCode()).isEqualTo(status));
    }
    private int zona(String s) {
        return jdbc.queryForObject("INSERT INTO zona_estudio(nombre,poligono) VALUES (?,ST_GeomFromText('POLYGON((0 0,2 0,2 2,0 2,0 0))',4326)) RETURNING id", Integer.class, "Kriging " + s);
    }
    private int contaminante() {
        String codigo = "K" + UUID.randomUUID().toString().substring(0, 8);
        return jdbc.queryForObject("INSERT INTO contaminante(codigo,nombre,unidad,valor_min,valor_max) VALUES (?, ?, 'test', 0, 1000) RETURNING id",
                Integer.class, codigo, "Kriging test");
    }
    private int estacion(String codigo, double lon, double lat) {
        return jdbc.queryForObject("INSERT INTO estacion(codigo,nombre,ubicacion) VALUES (?, ?, ST_SetSRID(ST_MakePoint(?,?),4326)) RETURNING id", Integer.class, codigo, codigo, lon, lat);
    }
    private void medicion(int estacion, int contaminante, double valor) {
        jdbc.update("INSERT INTO medicion(estacion_id,contaminante_id,valor,fecha_hora) VALUES (?,?,?,'2025-06-01 12:00:00')", estacion, contaminante, valor);
    }
}
