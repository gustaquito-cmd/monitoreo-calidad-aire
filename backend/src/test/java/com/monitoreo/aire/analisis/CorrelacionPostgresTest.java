package com.monitoreo.aire.analisis;

import static org.assertj.core.api.Assertions.*;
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
@EnabledIfEnvironmentVariable(named = "CORRELACION_INTEGRATION_TEST", matches = "true")
class CorrelacionPostgresTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired CorrelacionService service;

    @Test
    void emparejaPorEstacionYHoraUtcYFiltra() {
        String s = UUID.randomUUID().toString().substring(0, 8);
        int contaminante = jdbc.queryForObject("INSERT INTO contaminante(codigo,nombre,unidad,valor_min,valor_max) VALUES (?,'Correlación','u',0,100) RETURNING id", Integer.class, "C" + s);
        int a = estacion("A" + s), b = estacion("B" + s);
        for (int i = 0; i < 3; i++) {
            String hora = "2025-01-01 0" + i;
            medicion(a, contaminante, i * 10 + 5, hora + ":10:00");
            medicion(a, contaminante, i * 10 + 15, hora + ":30:00");
            observacion(a, i + 0.5, i + 1, 350, hora + ":20:00");
            observacion(a, i + 1.5, i + 3, 10, hora + ":40:00");
            medicion(b, contaminante, 30 - i * 10, hora + ":15:00");
            observacion(b, i + 1, i + 2, null, hora + ":45:00");
        }
        Instant desde = Instant.parse("2025-01-01T00:00:00Z"), hasta = Instant.parse("2025-01-01T03:00:00Z");
        var uno = service.analizar(contaminante, a, "TEMPERATURA", desde, hasta);
        assertThat(uno.pares()).isEqualTo(3);
        assertThat(uno.coeficientePearson()).isCloseTo(1, within(1e-12));
        assertThat(uno.puntos().get(0).horaUtc()).isEqualTo(desde);
        assertThat(uno.puntos().get(0).variable()).isCloseTo(1, within(1e-12));
        assertThat(uno.puntos().get(0).concentracion()).isCloseTo(10, within(1e-12));
        double direccion = uno.puntos().get(0).direccionViento();
        assertThat(Math.min(direccion, 360 - direccion)).isLessThan(1e-9);
        assertThat(service.analizar(contaminante, b, "TEMPERATURA", desde, hasta).coeficientePearson()).isCloseTo(-1, within(1e-12));
        assertThat(service.analizar(contaminante, null, "VELOCIDAD_VIENTO", desde, hasta).pares()).isEqualTo(6);
        error(HttpStatus.UNPROCESSABLE_ENTITY, () -> service.analizar(contaminante, a, "TEMPERATURA", desde, desde.plusSeconds(3599)));
        error(HttpStatus.BAD_REQUEST, () -> service.analizar(contaminante, a, "TEMPERATURA", desde, desde));
        error(HttpStatus.BAD_REQUEST, () -> service.analizar(contaminante, a, "OTRA", desde, hasta));
        error(HttpStatus.NOT_FOUND, () -> service.analizar(Integer.MAX_VALUE, a, "TEMPERATURA", desde, hasta));
        error(HttpStatus.NOT_FOUND, () -> service.analizar(contaminante, Integer.MAX_VALUE, "TEMPERATURA", desde, hasta));
        jdbc.update("UPDATE observacion_meteorologica SET temperatura_c=1 WHERE estacion_id=?", a);
        error(HttpStatus.UNPROCESSABLE_ENTITY, () -> service.analizar(contaminante, a, "TEMPERATURA", desde, hasta));
    }

    private int estacion(String codigo) {
        return jdbc.queryForObject("INSERT INTO estacion(codigo,nombre,ubicacion) VALUES (?,'Correlación',ST_SetSRID(ST_MakePoint(-99,19),4326)) RETURNING id", Integer.class, codigo);
    }
    private void medicion(int estacion, int contaminante, double valor, String fecha) {
        jdbc.update("INSERT INTO medicion(estacion_id,contaminante_id,valor,fecha_hora) VALUES (?,?,?,?::timestamp)", estacion, contaminante, valor, fecha);
    }
    private void observacion(int estacion, double temperatura, double viento, Integer direccion, String fecha) {
        jdbc.update("INSERT INTO observacion_meteorologica(estacion_id,temperatura_c,viento_velocidad_ms,viento_direccion_grados,fecha_hora) VALUES (?,?,?,?,?::timestamp)",
                estacion, temperatura, viento, direccion, fecha);
    }
    private void error(HttpStatus status, Runnable op) {
        assertThatThrownBy(op::run).isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(status));
    }
}
