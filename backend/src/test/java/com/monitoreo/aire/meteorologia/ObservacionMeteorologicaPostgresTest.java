package com.monitoreo.aire.meteorologia;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import com.monitoreo.aire.meteorologia.ObservacionMeteorologicaDtos.Request;
import com.monitoreo.aire.meteorologia.ObservacionMeteorologicaDtos.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "METEOROLOGIA_INTEGRATION_TEST", matches = "true")
class ObservacionMeteorologicaPostgresTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired ObservacionMeteorologicaService service;

    @Test
    void filtrosCombinadosPersistenciaYLimitesInclusivos() {
        String sufijo = UUID.randomUUID().toString().substring(0, 12);
        Integer estacion1 = estacion("M1" + sufijo);
        Integer estacion2 = estacion("M2" + sufijo);
        Instant fecha1 = Instant.parse("2025-01-02T03:04:05Z");
        Instant fecha2 = Instant.parse("2025-01-03T03:04:05Z");
        Response esperada = service.crear(new Request(estacion1, 21.5, 3.0, 360.0, fecha1));
        service.crear(new Request(estacion1, null, 0.0, null, fecha2));
        service.crear(new Request(estacion2, 15.0, null, null, fecha2));

        assertThat(service.listar(estacion1, null, null)).hasSize(2);
        assertThat(service.listar(null, fecha1, fecha1))
                .extracting(Response::id).contains(esperada.id());
        assertThat(service.listar(estacion1, fecha1, fecha1))
                .extracting(Response::id).containsExactly(esperada.id());
        assertThat(service.listar(estacion2, fecha1, fecha1)).isEmpty();
        Response recuperada = service.consultar(esperada.id());
        assertThat(recuperada.temperatura()).isEqualTo(21.5);
        assertThat(recuperada.velocidadViento()).isEqualTo(3.0);
        assertThat(recuperada.direccionViento()).isEqualTo(360.0);
        assertThat(recuperada.fechaHora()).isEqualTo(fecha1);
    }

    private Integer estacion(String codigo) {
        return jdbc.queryForObject("""
                INSERT INTO estacion (codigo,nombre,ubicacion,activa)
                VALUES (?, 'Prueba integración meteorología', ST_SetSRID(ST_MakePoint(-99,19),4326), true)
                RETURNING id
                """, Integer.class, codigo);
    }
}
