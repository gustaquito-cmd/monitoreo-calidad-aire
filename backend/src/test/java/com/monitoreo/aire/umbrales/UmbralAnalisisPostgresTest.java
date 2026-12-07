package com.monitoreo.aire.umbrales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import com.monitoreo.aire.analisis.AnalisisService;
import com.monitoreo.aire.analisis.LimiteAnalisisException;
import com.monitoreo.aire.umbrales.UmbralDtos.Request;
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
@EnabledIfEnvironmentVariable(named = "FASE6_INTEGRATION_TEST", matches = "true")
class UmbralAnalisisPostgresTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired UmbralService umbrales;
    @Autowired AnalisisService analisis;

    @Test
    void CRUDClasificacionFiltrosYEstadisticas() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        int contaminante = jdbc.queryForObject("""
                INSERT INTO contaminante(codigo,nombre,unidad,valor_min,valor_max)
                VALUES (?, 'Prueba', 'u', 0, 100) RETURNING id
                """, Integer.class, "T" + sufijo);
        int estacion = jdbc.queryForObject("""
                INSERT INTO estacion(codigo,nombre,ubicacion,activa)
                VALUES (?, 'Prueba fase 6', ST_SetSRID(ST_MakePoint(-99,19),4326), true) RETURNING id
                """, Integer.class, "T" + sufijo);
        int otraEstacion = jdbc.queryForObject("""
                INSERT INTO estacion(codigo,nombre,ubicacion,activa)
                VALUES (?, 'Otra estación fase 6', ST_SetSRID(ST_MakePoint(-98,20),4326), true) RETURNING id
                """, Integer.class, "U" + sufijo);
        int otroContaminante = jdbc.queryForObject("""
                INSERT INTO contaminante(codigo,nombre,unidad,valor_min,valor_max)
                VALUES (?, 'Otro', 'u', 0, 100) RETURNING id
                """, Integer.class, "U" + sufijo);
        var bajo = umbrales.crear(new Request(contaminante, "Primero", 0.0, 10.0, "#123456"));
        var alto = umbrales.crear(new Request(contaminante, "Segundo", 10.0, null, "#654321"));
        assertThat(umbrales.listar(contaminante)).hasSize(2);
        assertThat(umbrales.consultar(bajo.id()).nivel()).isEqualTo("Primero");
        assertThat(umbrales.editar(bajo.id(), new Request(contaminante, "Editado", 0.0, 10.0, "#123456")).nivel()).isEqualTo("Editado");
        var rangos = umbrales.listar(contaminante);
        assertThat(umbrales.clasificar(contaminante, 0, rangos).nivel()).isEqualTo("Editado");
        assertThat(umbrales.clasificar(contaminante, 9.999, rangos).nivel()).isEqualTo("Editado");
        assertThat(umbrales.clasificar(contaminante, 10, rangos).nivel()).isEqualTo("Segundo");
        assertThat(umbrales.clasificar(contaminante, -1, rangos).nivel()).isEqualTo("Sin clasificación");
        assertThatThrownBy(() -> umbrales.crear(new Request(contaminante, "Solape", 9.0, 11.0, "#123456")))
                .isInstanceOf(UmbralConflictoException.class);
        assertThatThrownBy(() -> umbrales.crear(new Request(contaminante, "Inválido", 2.0, 2.0, "#123456")))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> umbrales.crear(new Request(contaminante, "NaN", Double.NaN, null, "#123456")))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> umbrales.crear(new Request(999999, "Sin contaminante", 0.0, null, "#123456")))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        for (int i = 0; i < 3; i++) {
            jdbc.update("INSERT INTO medicion(estacion_id,contaminante_id,valor,fecha_hora) VALUES (?,?,?,?::timestamp)",
                    i == 2 ? otraEstacion : estacion, contaminante, new double[] {-1, 10, 20}[i], "2025-01-0" + (i + 1) + " 00:00:00");
        }
        jdbc.update("INSERT INTO medicion(estacion_id,contaminante_id,valor,fecha_hora) VALUES (?,?,?,?::timestamp)",
                estacion, otroContaminante, 50, "2025-01-02 00:00:00");
        var todo = analisis.consultar(contaminante, null, null);
        assertThat(todo.cantidad()).isEqualTo(3);
        assertThat(todo.minimo()).isEqualTo(-1);
        assertThat(todo.maximo()).isEqualTo(20);
        assertThat(todo.promedio()).isEqualByComparingTo("9.666666666666666666666666666666667");
        assertThat(todo.mediciones().get(0).clasificacion().nivel()).isEqualTo("Segundo");
        assertThat(todo.mediciones().get(1).clasificacion().nivel()).isEqualTo("Segundo");
        assertThat(todo.mediciones().get(2).clasificacion().nivel()).isEqualTo("Sin clasificación");
        assertThat(todo.mediciones().get(2).clasificacion().colorHex()).isNull();
        assertThat(todo.mediciones().get(0).latitud()).isEqualTo(20);
        assertThat(todo.mediciones().get(0).longitud()).isEqualTo(-98);
        assertThat(todo.mediciones().get(0).contaminante()).isEqualTo("T" + sufijo);
        var filtrado = analisis.consultar(contaminante, Instant.parse("2025-01-02T00:00:00Z"), Instant.parse("2025-01-02T00:00:00Z"));
        assertThat(filtrado.cantidad()).isEqualTo(1);
        assertThat(filtrado.mediciones().get(0).valor()).isEqualTo(10);
        var otro = analisis.consultar(otroContaminante, Instant.parse("2025-01-02T00:00:00Z"), Instant.parse("2025-01-02T00:00:00Z"));
        assertThat(otro.cantidad()).isEqualTo(1);
        assertThat(otro.mediciones().get(0).valor()).isEqualTo(50);
        assertThat(otro.mediciones().get(0).clasificacion().nivel()).isEqualTo("Sin clasificación");
        var vacio = analisis.consultar(contaminante, Instant.parse("2026-01-01T00:00:00Z"), null);
        assertThat(vacio.cantidad()).isZero();
        assertThat(vacio.minimo()).isNull();
        assertThat(vacio.maximo()).isNull();
        assertThat(vacio.promedio()).isNull();
        umbrales.eliminar(alto.id());
        assertThat(umbrales.listar(contaminante)).hasSize(1);
        jdbc.update("""
                INSERT INTO medicion(estacion_id,contaminante_id,valor,fecha_hora)
                SELECT ?, ?, 1, '2025-01-04'::timestamp FROM generate_series(1,4997)
                """, estacion, contaminante);
        assertThat(analisis.consultar(contaminante, null, null).cantidad()).isEqualTo(5000);
        jdbc.update("""
                INSERT INTO medicion(estacion_id,contaminante_id,valor,fecha_hora)
                VALUES (?, ?, 1, '2025-01-04'::timestamp)
                """, estacion, contaminante);
        assertThatThrownBy(() -> analisis.consultar(contaminante, null, null))
                .isInstanceOf(LimiteAnalisisException.class);
    }
}
