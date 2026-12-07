package com.monitoreo.aire.mapa;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import com.monitoreo.aire.mapa.MapaDtos.Estacion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "MAPA_INTEGRATION_TEST", matches = "true")
class MapaPostgresTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired MapaRepository mapa;

    @Test
    void recuperaUltimosDatosYEstacionesSinDatos() {
        String sufijo = UUID.randomUUID().toString().substring(0, 12);
        Integer activa = estacion("A" + sufijo, true);
        Integer inactiva = estacion("I" + sufijo, false);
        Integer contaminante = jdbc.queryForObject("SELECT id FROM contaminante WHERE codigo = 'PM10'", Integer.class);
        jdbc.update("INSERT INTO medicion (estacion_id, contaminante_id, valor, fecha_hora) VALUES (?, ?, ?, ?::timestamp)",
                activa, contaminante, 10.0, "2025-01-01 03:04:05");
        jdbc.update("INSERT INTO medicion (estacion_id, contaminante_id, valor, fecha_hora) VALUES (?, ?, ?, ?::timestamp)",
                activa, contaminante, 22.0, "2025-01-02 03:04:05");
        jdbc.update("INSERT INTO medicion (estacion_id, contaminante_id, valor, fecha_hora) VALUES (?, ?, ?, ?::timestamp)",
                activa, contaminante, 99.0, "2025-01-02 03:04:05");
        jdbc.update("""
                INSERT INTO observacion_meteorologica
                (estacion_id, temperatura_c, viento_velocidad_ms, viento_direccion_grados, fecha_hora)
                VALUES (?, ?, ?, ?, ?::timestamp)
                """, activa, 20.5, 3.0, 270.0, "2025-01-03 04:05:06");

        Estacion resultado = mapa.listar().stream().filter(e -> e.id().equals(activa)).findFirst().orElseThrow();
        assertThat(resultado.latitud()).isEqualTo(19.25);
        assertThat(resultado.longitud()).isEqualTo(-99.75);
        assertThat(resultado.ultimaMedicion().valor()).isEqualTo(22.0);
        assertThat(resultado.ultimaMedicion().contaminante()).isEqualTo("PM10");
        assertThat(resultado.ultimaMedicion().fechaHora()).isEqualTo(Instant.parse("2025-01-02T03:04:05Z"));
        assertThat(resultado.ultimaMeteorologia().temperatura()).isEqualTo(20.5);
        assertThat(resultado.ultimaMeteorologia().velocidadViento()).isEqualTo(3.0);
        assertThat(resultado.ultimaMeteorologia().direccionViento()).isEqualTo(270.0);
        assertThat(resultado.ultimaMeteorologia().fechaHora()).isEqualTo(Instant.parse("2025-01-03T04:05:06Z"));
        Estacion sinDatos = mapa.listar().stream().filter(e -> e.id().equals(inactiva)).findFirst().orElseThrow();
        assertThat(sinDatos.activa()).isFalse();
        assertThat(sinDatos.ultimaMedicion()).isNull();
        assertThat(sinDatos.ultimaMeteorologia()).isNull();
    }

    private Integer estacion(String codigo, boolean activa) {
        return jdbc.queryForObject("""
                INSERT INTO estacion (codigo, nombre, ubicacion, activa)
                VALUES (?, 'Prueba mapa', ST_SetSRID(ST_MakePoint(-99.75,19.25),4326), ?)
                RETURNING id
                """, Integer.class, codigo, activa);
    }
}
