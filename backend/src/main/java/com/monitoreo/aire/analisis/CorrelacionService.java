package com.monitoreo.aire.analisis;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import com.monitoreo.aire.analisis.CorrelacionDtos.Contaminante;
import com.monitoreo.aire.analisis.CorrelacionDtos.Punto;
import com.monitoreo.aire.analisis.CorrelacionDtos.Resultado;
import com.monitoreo.aire.tiempo.FechasUtc;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CorrelacionService {
    private final JdbcTemplate jdbc;

    public CorrelacionService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional(readOnly = true)
    public Resultado analizar(int contaminanteId, Integer estacionId, String variable, Instant desde, Instant hasta) {
        if (contaminanteId <= 0 || (estacionId != null && estacionId <= 0)
                || desde == null || hasta == null || !desde.isBefore(hasta)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        String columna = switch (variable == null ? "" : variable) {
            case "TEMPERATURA" -> "temperatura_c";
            case "VELOCIDAD_VIENTO" -> "viento_velocidad_ms";
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        };
        Contaminante contaminante = jdbc.query("SELECT id,codigo,unidad FROM contaminante WHERE id=?",
                (rs, row) -> new Contaminante(rs.getInt(1), rs.getString(2), rs.getString(3)), contaminanteId)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (estacionId != null && jdbc.query("SELECT id FROM estacion WHERE id=?",
                (rs, row) -> rs.getInt(1), estacionId).isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String filtro = estacionId == null ? "" : " AND estacion_id=?";
        List<Object> parametros = new ArrayList<>(List.of(contaminanteId, FechasUtc.local(desde), FechasUtc.local(hasta)));
        if (estacionId != null) parametros.add(estacionId);
        parametros.add(FechasUtc.local(desde));
        parametros.add(FechasUtc.local(hasta));
        if (estacionId != null) parametros.add(estacionId);
        List<Punto> puntos = jdbc.query("""
                WITH mediciones AS (
                  SELECT estacion_id, date_trunc('hour', fecha_hora) hora, avg(valor) concentracion
                  FROM medicion WHERE contaminante_id=? AND fecha_hora>=? AND fecha_hora<=?
                """ + filtro + """
                  GROUP BY estacion_id, hora
                ), observaciones AS (
                  SELECT estacion_id, date_trunc('hour', fecha_hora) hora, avg(%s) variable,
                    avg(sin(radians(viento_direccion_grados))) seno,
                    avg(cos(radians(viento_direccion_grados))) coseno
                  FROM observacion_meteorologica WHERE fecha_hora>=? AND fecha_hora<=? AND %s IS NOT NULL
                """.formatted(columna, columna) + filtro + """
                  GROUP BY estacion_id, hora
                )
                SELECT m.estacion_id, e.nombre, m.hora, m.concentracion, o.variable,
                  CASE WHEN abs(o.seno)+abs(o.coseno)>1e-12
                    THEN degrees(atan2(o.seno,o.coseno)) ELSE NULL END direccion
                FROM mediciones m JOIN observaciones o ON o.estacion_id=m.estacion_id AND o.hora=m.hora
                JOIN estacion e ON e.id=m.estacion_id ORDER BY m.hora, m.estacion_id
                """, (rs, row) -> {
                    Double direccion = rs.getObject("direccion", Double.class);
                    return new Punto(rs.getInt("estacion_id"), rs.getString("nombre"),
                            rs.getObject("hora", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                            rs.getDouble("variable"), rs.getDouble("concentracion"),
                            direccion == null ? null : (direccion + 360) % 360);
                }, parametros.toArray());
        var stats = CorrelacionMatematica.calcular(puntos);
        return new Resultado(contaminante, variable, desde, hasta, estacionId, puntos.size(), stats.r(),
                stats.direccion(), stats.intensidad(), stats.mediaY(), stats.mediaX(),
                stats.desviacionY(), stats.desviacionX(), puntos);
    }
}
