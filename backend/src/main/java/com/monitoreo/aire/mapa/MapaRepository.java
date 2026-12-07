package com.monitoreo.aire.mapa;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import com.monitoreo.aire.mapa.MapaDtos.Estacion;
import com.monitoreo.aire.mapa.MapaDtos.Medicion;
import com.monitoreo.aire.mapa.MapaDtos.Meteorologia;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MapaRepository {
    private final JdbcTemplate jdbc;

    public MapaRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Estacion> listar() {
        return jdbc.query("""
                SELECT e.id, e.nombre, e.codigo, ST_Y(e.ubicacion) AS latitud,
                       ST_X(e.ubicacion) AS longitud, e.elevacion_msnm, e.activa,
                       m.contaminante_id, m.codigo AS contaminante, m.valor, m.unidad, m.fecha_hora AS fecha_medicion,
                       o.temperatura_c, o.viento_velocidad_ms, o.viento_direccion_grados,
                       o.fecha_hora AS fecha_meteorologia
                FROM estacion e
                LEFT JOIN LATERAL (
                    SELECT c.id AS contaminante_id, c.codigo, c.unidad, med.valor, med.fecha_hora
                    FROM medicion med JOIN contaminante c ON c.id = med.contaminante_id
                    WHERE med.estacion_id = e.id
                    ORDER BY med.fecha_hora DESC, med.id ASC LIMIT 1
                ) m ON TRUE
                LEFT JOIN LATERAL (
                    SELECT temperatura_c, viento_velocidad_ms, viento_direccion_grados, fecha_hora
                    FROM observacion_meteorologica obs
                    WHERE obs.estacion_id = e.id
                    ORDER BY obs.fecha_hora DESC, obs.id ASC LIMIT 1
                ) o ON TRUE
                ORDER BY e.id
                """, (rs, row) -> {
            LocalDateTime fechaMedicion = rs.getObject("fecha_medicion", LocalDateTime.class);
            LocalDateTime fechaMeteorologia = rs.getObject("fecha_meteorologia", LocalDateTime.class);
            Medicion medicion = fechaMedicion == null ? null : new Medicion(rs.getInt("contaminante_id"),
                    rs.getString("contaminante"), rs.getDouble("valor"), rs.getString("unidad"),
                    fechaMedicion.toInstant(ZoneOffset.UTC), null);
            Meteorologia meteorologia = fechaMeteorologia == null ? null : new Meteorologia(
                    rs.getObject("temperatura_c", Double.class), rs.getObject("viento_velocidad_ms", Double.class),
                    rs.getObject("viento_direccion_grados", Double.class), fechaMeteorologia.toInstant(ZoneOffset.UTC));
            return new Estacion(rs.getInt("id"), rs.getString("nombre"), rs.getString("codigo"),
                    rs.getDouble("latitud"), rs.getDouble("longitud"), rs.getObject("elevacion_msnm", Double.class),
                    rs.getBoolean("activa"), medicion, meteorologia);
        });
    }
}
