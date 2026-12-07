package com.monitoreo.aire.reportes;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import com.monitoreo.aire.analisis.TemporalService;
import com.monitoreo.aire.reportes.ReporteDtos.*;
import com.monitoreo.aire.tiempo.FechasUtc;
import com.monitoreo.aire.umbrales.UmbralDtos.Response;
import com.monitoreo.aire.umbrales.UmbralService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ReporteService {
    private static final int LIMITE_CSV = 50000;
    private static final MathContext PRECISION = MathContext.DECIMAL128;
    private final JdbcTemplate jdbc;
    private final UmbralService umbrales;
    private final TemporalService temporal;

    public ReporteService(JdbcTemplate jdbc, UmbralService umbrales, TemporalService temporal) {
        this.jdbc = jdbc;
        this.umbrales = umbrales;
        this.temporal = temporal;
    }

    private record Contaminante(String codigo, String nombre, String unidad) {}
    private record Identidad(int id, String codigo, String nombre) {}
    private record Grupo(Identidad estacion, long cantidad, double minimo, double maximo, BigDecimal suma,
                         Instant primera, Instant ultima) {}
    public record Csv(String nombreArchivo, String contenido) {}
    private static final String FILTRO = " m.contaminante_id=? AND m.fecha_hora>=? AND m.fecha_hora<=?";

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Reporte consultar(int contaminanteId, Integer estacionId, Instant desde, Instant hasta, int page, int size) {
        validar(contaminanteId, estacionId, desde, hasta);
        if (page < 0 || size < 1 || size > 200) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Contaminante c = contaminante(contaminanteId);
        Identidad estacion = estacion(estacionId);
        List<Response> configurados = umbrales.listar(contaminanteId);
        List<Object> parametros = parametros(contaminanteId, estacionId, desde, hasta);
        List<Grupo> grupos = jdbc.query("""
                SELECT e.id, e.codigo, e.nombre, count(*) cantidad, min(m.valor) minimo, max(m.valor) maximo,
                       sum(m.valor::numeric) suma, min(m.fecha_hora) primera, max(m.fecha_hora) ultima
                FROM medicion m JOIN estacion e ON e.id=m.estacion_id WHERE
                """ + FILTRO + filtroEstacion(estacionId) + """
                 GROUP BY e.id, e.codigo, e.nombre ORDER BY avg(m.valor::numeric) DESC, e.codigo ASC, e.id ASC
                """, (rs, row) -> new Grupo(new Identidad(rs.getInt("id"), rs.getString("codigo"), rs.getString("nombre")),
                        rs.getLong("cantidad"), rs.getDouble("minimo"), rs.getDouble("maximo"), rs.getBigDecimal("suma"),
                        instante(rs.getObject("primera", LocalDateTime.class)), instante(rs.getObject("ultima", LocalDateTime.class))),
                parametros.toArray());
        List<Estacion> porEstacion = new ArrayList<>();
        long cantidad = 0;
        BigDecimal suma = BigDecimal.ZERO;
        Double minimo = null, maximo = null;
        Instant primera = null, ultima = null;
        for (Grupo g : grupos) {
            if (!Double.isFinite(g.minimo()) || !Double.isFinite(g.maximo())) throw new IllegalStateException("Medición no finita en base de datos");
            BigDecimal promedio = g.suma().divide(BigDecimal.valueOf(g.cantidad()), PRECISION);
            var clase = umbrales.clasificar(contaminanteId, promedio.doubleValue(), configurados);
            porEstacion.add(new Estacion(g.estacion().id(), g.estacion().codigo(), g.estacion().nombre(), g.cantidad(),
                    g.minimo(), g.maximo(), promedio, clase.nivel(), clase.colorHex()));
            cantidad = Math.addExact(cantidad, g.cantidad());
            suma = suma.add(g.suma());
            minimo = minimo == null ? g.minimo() : Math.min(minimo, g.minimo());
            maximo = maximo == null ? g.maximo() : Math.max(maximo, g.maximo());
            primera = primera == null || g.primera().isBefore(primera) ? g.primera() : primera;
            ultima = ultima == null || g.ultima().isAfter(ultima) ? g.ultima() : ultima;
        }
        BigDecimal promedio = cantidad == 0 ? null : suma.divide(BigDecimal.valueOf(cantidad), PRECISION);
        var clase = promedio == null ? null : umbrales.clasificar(contaminanteId, promedio.doubleValue(), configurados);
        Resumen resumen = new Resumen(cantidad, minimo, maximo, promedio, primera, ultima,
                clase == null ? null : clase.nivel(), clase == null ? null : clase.colorHex());
        String agrupacion = agrupacion(desde, hasta);
        var serie = temporal.temporal(contaminanteId, estacionId, desde, hasta, agrupacion).serie();
        List<Object> paginados = new ArrayList<>(parametros);
        paginados.add(size);
        paginados.add((long) page * size);
        List<Detalle> detalle = jdbc.query("""
                SELECT m.id, e.id estacion_id, e.codigo, e.nombre, m.fecha_hora, m.valor
                FROM medicion m JOIN estacion e ON e.id=m.estacion_id WHERE
                """ + FILTRO + filtroEstacion(estacionId) + " ORDER BY m.fecha_hora DESC, m.id ASC LIMIT ? OFFSET ?",
                (rs, row) -> {
                    double valor = rs.getDouble("valor");
                    if (!Double.isFinite(valor)) throw new IllegalStateException("Medición no finita en base de datos");
                    var clasificacion = umbrales.clasificar(contaminanteId, valor, configurados);
                    return new Detalle(rs.getLong("id"), rs.getInt("estacion_id"), rs.getString("codigo"),
                            rs.getString("nombre"), instante(rs.getObject("fecha_hora", LocalDateTime.class)),
                            valor, c.unidad(), clasificacion.nivel(), clasificacion.colorHex());
                }, paginados.toArray());
        Metadata metadata = new Metadata(contaminanteId, c.codigo(), c.nombre(), c.unidad(), estacionId,
                estacion == null ? null : estacion.codigo(), estacion == null ? null : estacion.nombre(),
                desde, hasta, Instant.now(), cantidad, grupos.size());
        long totalPages = cantidad / size + (cantidad % size == 0 ? 0 : 1);
        return new Reporte(metadata, resumen, porEstacion, agrupacion, serie,
                new Pagina(page, size, cantidad, totalPages, detalle));
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Csv csv(int contaminanteId, Integer estacionId, Instant desde, Instant hasta) {
        validar(contaminanteId, estacionId, desde, hasta);
        Contaminante c = contaminante(contaminanteId);
        estacion(estacionId);
        List<Response> configurados = umbrales.listar(contaminanteId);
        List<Object> params = parametros(contaminanteId, estacionId, desde, hasta);
        Long cantidad = jdbc.queryForObject("SELECT count(*) FROM medicion m WHERE " + FILTRO + filtroEstacion(estacionId),
                Long.class, params.toArray());
        if (cantidad == null) throw new IllegalStateException("No se pudo contar las mediciones");
        if (cantidad > LIMITE_CSV) throw new LimiteCsvException();
        StringBuilder csv = new StringBuilder("fecha_hora_utc,estacion_codigo,estacion_nombre,contaminante,valor,unidad,clasificacion\r\n");
        jdbc.query("""
                SELECT e.codigo, e.nombre, m.fecha_hora, m.valor FROM medicion m
                JOIN estacion e ON e.id=m.estacion_id WHERE
                """ + FILTRO + filtroEstacion(estacionId) + " ORDER BY m.fecha_hora DESC, m.id ASC", rs -> {
                    double valor = rs.getDouble("valor");
                    if (!Double.isFinite(valor)) throw new IllegalStateException("Medición no finita en base de datos");
                    var clasificacion = umbrales.clasificar(contaminanteId, valor, configurados);
                    csv.append(celda(instante(rs.getObject("fecha_hora", LocalDateTime.class)).toString())).append(',')
                            .append(celda(rs.getString("codigo"))).append(',').append(celda(rs.getString("nombre"))).append(',')
                            .append(celda(c.codigo())).append(',').append(valor).append(',').append(celda(c.unidad()))
                            .append(',').append(celda(clasificacion.nivel())).append("\r\n");
                }, params.toArray());
        String codigoSeguro = c.codigo().replaceAll("[^A-Za-z0-9_-]", "_");
        return new Csv("reporte_" + codigoSeguro + "_" + desde.toString().substring(0, 10) + "_"
                + hasta.toString().substring(0, 10) + ".csv", csv.toString());
    }

    static String celda(String texto) {
        String valor = texto;
        String sinEspacios = valor.stripLeading();
        if (!sinEspacios.isEmpty() && "=+-@".indexOf(sinEspacios.charAt(0)) >= 0) valor = "'" + valor;
        return "\"" + valor.replace("\"", "\"\"") + "\"";
    }

    private String agrupacion(Instant desde, Instant hasta) {
        Duration duracion = Duration.between(desde, hasta);
        if (duracion.compareTo(Duration.ofDays(31)) <= 0) return "DIA";
        if (duracion.compareTo(Duration.ofDays(180)) <= 0) return "SEMANA";
        if (duracion.compareTo(Duration.ofDays(730)) <= 0) return "MES";
        return "ANIO";
    }

    private void validar(int contaminanteId, Integer estacionId, Instant desde, Instant hasta) {
        if (contaminanteId <= 0 || (estacionId != null && estacionId <= 0) || desde == null || hasta == null || desde.isAfter(hasta))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }

    private Contaminante contaminante(int id) {
        return jdbc.query("SELECT codigo,nombre,unidad FROM contaminante WHERE id=?",
                (rs, row) -> new Contaminante(rs.getString(1), rs.getString(2), rs.getString(3)), id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private Identidad estacion(Integer id) {
        if (id == null) return null;
        return jdbc.query("SELECT id,codigo,nombre FROM estacion WHERE id=?",
                (rs, row) -> new Identidad(rs.getInt(1), rs.getString(2), rs.getString(3)), id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private String filtroEstacion(Integer id) { return id == null ? "" : " AND m.estacion_id=?"; }
    private Instant instante(LocalDateTime fecha) { return fecha.toInstant(ZoneOffset.UTC); }
    private List<Object> parametros(int contaminanteId, Integer estacionId, Instant desde, Instant hasta) {
        List<Object> params = new ArrayList<>(List.of(contaminanteId, FechasUtc.local(desde), FechasUtc.local(hasta)));
        if (estacionId != null) params.add(estacionId);
        return params;
    }
}
