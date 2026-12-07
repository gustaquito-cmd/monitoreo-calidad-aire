package com.monitoreo.aire.zonas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import com.monitoreo.aire.zonas.ZonaEstudioDtos.Geometria;
import com.monitoreo.aire.zonas.ZonaEstudioDtos.Request;
import com.monitoreo.aire.estaciones.EstacionService;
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
@EnabledIfEnvironmentVariable(named = "ZONAS_INTEGRATION_TEST", matches = "true")
class ZonaPostgresTest {
    @Autowired ZonaEstudioService zonas;
    @Autowired JdbcTemplate jdbc;
    @Autowired EstacionService estaciones;

    private Geometria polygon(List<List<Double>> ring) { return new Geometria("Polygon", List.of(ring)); }
    private Geometria cuadrado() { return polygon(List.of(List.of(-100.0, 19.0), List.of(-98.0, 19.0),
            List.of(-98.0, 21.0), List.of(-100.0, 21.0), List.of(-100.0, 19.0))); }

    @Test
    void persisteYConsultaRelacionYEspacio() {
        String s = UUID.randomUUID().toString().substring(0, 8);
        var zona = zonas.crear(new Request("Zona " + s, "Descripción", cuadrado()));
        var otra = zonas.crear(new Request("Otra " + s, null, cuadrado()));
        assertThat(zonas.listar()).extracting(ZonaEstudioDtos.Response::id).contains(zona.id(), otra.id());
        assertThat(zonas.consultar(zona.id()).geometria().type()).isEqualTo("Polygon");
        assertThat(zonas.editar(zona.id(), new Request("Editada " + s, null, cuadrado())).nombre()).startsWith("Editada");
        Integer dentro = estacion("D" + s, -99, 20, zona.id());
        Integer borde = estacion("B" + s, -100, 20, null);
        Integer fuera = estacion("F" + s, -101, 20, zona.id());
        var sinZona = new com.monitoreo.aire.estaciones.EstacionDtos.Request("B" + s, "Borde", null, 20.0, -100.0, null, null);
        assertThat(estaciones.editar(borde, sinZona).zonaId()).isNull();
        var asociada = new com.monitoreo.aire.estaciones.EstacionDtos.Request("B" + s, "Borde", null, 20.0, -100.0, null, otra.id());
        assertThat(estaciones.editar(borde, asociada).zonaId()).isEqualTo(otra.id());
        assertThat(estaciones.editar(borde, sinZona).zonaId()).isNull();
        var inexistente = new com.monitoreo.aire.estaciones.EstacionDtos.Request("B" + s, "Borde", null, 20.0, -100.0, null, 2147483647);
        assertThatThrownBy(() -> estaciones.editar(borde, inexistente)).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThat(zonas.estaciones(zona.id(), false)).extracting(ZonaEstudioDtos.Estacion::id).containsExactlyInAnyOrder(dentro, fuera);
        assertThat(zonas.estaciones(zona.id(), true)).extracting(ZonaEstudioDtos.Estacion::id).containsExactlyInAnyOrder(dentro, borde);
        assertThat(zonas.consultar(zona.id()).cantidadEstaciones()).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT ST_IsValid(poligono) AND ST_SRID(poligono)=4326 AND ST_GeometryType(poligono)='ST_Polygon' FROM zona_estudio WHERE id=?", Boolean.class, zona.id())).isTrue();
        zonas.eliminar(otra.id());
        assertThatThrownBy(() -> zonas.consultar(otra.id())).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void rechazaGeometriaInvalida() {
        for (Geometria g : List.of(
                new Geometria("MultiPolygon", List.of()),
                polygon(List.of(List.of(-100.0, 19.0), List.of(-98.0, 19.0), List.of(-98.0, 21.0), List.of(-100.0, 20.0))),
                polygon(List.of(List.of(-181.0, 19.0), List.of(-98.0, 19.0), List.of(-98.0, 21.0), List.of(-181.0, 19.0))),
                polygon(List.of(List.of(0.0, 0.0), List.of(1.0, 1.0), List.of(1.0, 0.0), List.of(0.0, 1.0), List.of(0.0, 0.0))))) {
            assertThatThrownBy(() -> zonas.crear(new Request("Inválida", null, g)))
                    .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
    }

    private Integer estacion(String codigo, double lon, double lat, Integer zona) {
        return jdbc.queryForObject("""
                INSERT INTO estacion(codigo,nombre,ubicacion,activa,zona_id)
                VALUES (?, 'Prueba zonas', ST_SetSRID(ST_MakePoint(?,?),4326), true, ?) RETURNING id
                """, Integer.class, codigo, lon, lat, zona);
    }
}
