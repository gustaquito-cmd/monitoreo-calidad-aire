package com.monitoreo.aire.mediciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import com.monitoreo.aire.mediciones.MedicionDtos.Request;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "MEDICIONES_INTEGRATION_TEST", matches = "true")
class MedicionPostgresTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired MedicionService service;

    @Test
    void filtrosCombinadosYLimitesInclusivos() {
        String sufijo = UUID.randomUUID().toString().substring(0, 12);
        Integer usuario = jdbc.queryForObject("""
                INSERT INTO usuario (nombre,email,password,rol_id)
                VALUES ('Prueba integración', ?, 'solo-prueba', (SELECT id FROM rol WHERE nombre='CONSULTA'))
                RETURNING id
                """, Integer.class, "integracion-" + sufijo + "@example.test");
        Integer estacion1 = estacion("A" + sufijo);
        Integer estacion2 = estacion("B" + sufijo);
        Integer pm25 = jdbc.queryForObject("SELECT id FROM contaminante WHERE codigo='PM2_5'", Integer.class);
        Integer pm10 = jdbc.queryForObject("SELECT id FROM contaminante WHERE codigo='PM10'", Integer.class);
        Instant fecha1 = Instant.parse("2025-01-02T03:04:05Z");
        Instant fecha2 = Instant.parse("2025-01-03T03:04:05Z");
        var esperada = service.crear(new Request(estacion1, pm25, 10.0, fecha1), usuario);
        service.crear(new Request(estacion1, pm10, 20.0, fecha2), usuario);
        service.crear(new Request(estacion2, pm25, 30.0, fecha2), usuario);

        assertThat(service.listar(estacion1, null, null, null)).hasSize(2);
        assertThat(service.listar(estacion1, pm25, null, null))
                .extracting(MedicionDtos.Response::id).containsExactly(esperada.id());
        assertThat(service.listar(estacion1, null, fecha2, fecha2)).hasSize(1);
        assertThat(service.listar(estacion1, pm25, fecha1, fecha1))
                .extracting(MedicionDtos.Response::id).containsExactly(esperada.id());
        assertThat(service.listar(estacion2, pm10, null, null)).isEmpty();
        assertThat(service.consultar(esperada.id()).registradorId()).isEqualTo(usuario);
    }

    private Integer estacion(String codigo) {
        return jdbc.queryForObject("""
                INSERT INTO estacion (codigo,nombre,ubicacion,activa)
                VALUES (?, 'Prueba integración', ST_SetSRID(ST_MakePoint(-99,19),4326), true)
                RETURNING id
                """, Integer.class, codigo);
    }
}
