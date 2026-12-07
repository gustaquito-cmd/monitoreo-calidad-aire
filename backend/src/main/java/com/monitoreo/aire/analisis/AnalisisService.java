package com.monitoreo.aire.analisis;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import com.monitoreo.aire.analisis.AnalisisDtos.Punto;
import com.monitoreo.aire.analisis.AnalisisDtos.Resultado;
import com.monitoreo.aire.tiempo.FechasUtc;
import com.monitoreo.aire.umbrales.UmbralService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AnalisisService {
    private static final int LIMITE = 5000;
    private final JdbcTemplate jdbc;
    private final UmbralService umbrales;

    public AnalisisService(JdbcTemplate jdbc, UmbralService umbrales) { this.jdbc = jdbc; this.umbrales = umbrales; }

    @Transactional(readOnly = true)
    public Resultado consultar(Integer contaminanteId, Instant desde, Instant hasta) {
        if (contaminanteId == null || contaminanteId <= 0 || (desde != null && hasta != null && desde.isAfter(hasta))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Integer existe = jdbc.queryForObject("SELECT count(*) FROM contaminante WHERE id=?", Integer.class, contaminanteId);
        if (existe == null || existe == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var configurados = umbrales.listar(contaminanteId);
        String sql = """
                SELECT m.id, e.id AS estacion_id, e.nombre, c.codigo AS contaminante, ST_Y(e.ubicacion) AS latitud,
                       ST_X(e.ubicacion) AS longitud, m.valor, c.unidad, m.fecha_hora
                FROM medicion m JOIN estacion e ON e.id=m.estacion_id
                JOIN contaminante c ON c.id=m.contaminante_id WHERE m.contaminante_id=?
                """;
        List<Object> parametros = new ArrayList<>();
        parametros.add(contaminanteId);
        if (desde != null) { sql += " AND m.fecha_hora>=?"; parametros.add(FechasUtc.local(desde)); }
        if (hasta != null) { sql += " AND m.fecha_hora<=?"; parametros.add(FechasUtc.local(hasta)); }
        sql += " ORDER BY m.fecha_hora DESC, m.id ASC LIMIT 5001";
        List<Punto> puntos = jdbc.query(sql, (rs, row) -> {
            double valor = rs.getDouble("valor");
            if (!Double.isFinite(valor)) throw new IllegalStateException("Medición no finita en base de datos");
            return new Punto(rs.getLong("id"), rs.getInt("estacion_id"), rs.getString("nombre"), rs.getString("contaminante"),
                    rs.getDouble("latitud"), rs.getDouble("longitud"), valor, rs.getString("unidad"),
                    rs.getObject("fecha_hora", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                    umbrales.clasificar(contaminanteId, valor, configurados));
        }, parametros.toArray());
        if (puntos.size() > LIMITE) throw new LimiteAnalisisException();
        if (puntos.isEmpty()) return new Resultado(0, null, null, null, puntos);
        double minimo = puntos.stream().mapToDouble(Punto::valor).min().orElseThrow();
        double maximo = puntos.stream().mapToDouble(Punto::valor).max().orElseThrow();
        BigDecimal suma = puntos.stream().map(p -> BigDecimal.valueOf(p.valor())).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Resultado(puntos.size(), minimo, maximo,
                suma.divide(BigDecimal.valueOf(puntos.size()), MathContext.DECIMAL128), puntos);
    }
}
