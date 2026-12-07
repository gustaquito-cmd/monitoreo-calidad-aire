package com.monitoreo.aire.analisis;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import com.monitoreo.aire.analisis.TemporalDtos.Comparacion;
import com.monitoreo.aire.analisis.TemporalDtos.Estadisticas;
import com.monitoreo.aire.analisis.TemporalDtos.Metadata;
import com.monitoreo.aire.analisis.TemporalDtos.Periodo;
import com.monitoreo.aire.analisis.TemporalDtos.Punto;
import com.monitoreo.aire.analisis.TemporalDtos.Serie;
import com.monitoreo.aire.tiempo.FechasUtc;
import com.monitoreo.aire.umbrales.UmbralDtos.Response;
import com.monitoreo.aire.umbrales.UmbralService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class TemporalService {
    private static final MathContext PRECISION = MathContext.DECIMAL128;
    private final JdbcTemplate jdbc;
    private final UmbralService umbrales;

    public TemporalService(JdbcTemplate jdbc, UmbralService umbrales) {
        this.jdbc = jdbc;
        this.umbrales = umbrales;
    }

    private record Contaminante(String codigo, String unidad) {}
    private record Agregado(Instant inicio, long cantidad, Double minimo, Double maximo, BigDecimal suma) {}

    @Transactional(readOnly = true)
    public Serie temporal(int contaminanteId, Integer estacionId, Instant desde, Instant hasta, String agrupacion) {
        validarRango(desde, hasta);
        String unidad = switch (agrupacion == null ? "" : agrupacion) {
            case "DIA" -> "day";
            case "SEMANA" -> "week";
            case "MES" -> "month";
            case "ANIO" -> "year";
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        };
        Contaminante contaminante = validarEntidades(contaminanteId, estacionId);
        List<Response> configurados = umbrales.listar(contaminanteId);
        List<Object> parametros = parametros(contaminanteId, estacionId, desde, hasta);
        parametros.add(0, unidad);
        List<Agregado> agregados = jdbc.query("""
                SELECT date_trunc(?, fecha_hora) inicio, count(*) cantidad, min(valor) minimo,
                       max(valor) maximo, sum(valor::numeric) suma
                FROM medicion WHERE contaminante_id=? AND fecha_hora>=? AND fecha_hora<=?
                """ + (estacionId == null ? "" : " AND estacion_id=?") + " GROUP BY 1 ORDER BY 1",
                (rs, row) -> new Agregado(rs.getObject("inicio", LocalDateTime.class).toInstant(ZoneOffset.UTC),
                        rs.getLong("cantidad"), rs.getObject("minimo", Double.class),
                        rs.getObject("maximo", Double.class), rs.getBigDecimal("suma")), parametros.toArray());
        List<Punto> serie = new ArrayList<>();
        long cantidad = 0;
        BigDecimal suma = BigDecimal.ZERO;
        Double minimo = null, maximo = null;
        for (Agregado a : agregados) {
            Estadisticas stats = estadisticas(a, contaminanteId, configurados);
            serie.add(new Punto(a.inicio(), a.cantidad(), a.minimo(), a.maximo(), stats.promedio(),
                    stats.clasificacion(), stats.colorHex()));
            cantidad = Math.addExact(cantidad, a.cantidad());
            suma = suma.add(a.suma());
            minimo = minimo == null ? a.minimo() : Math.min(minimo, a.minimo());
            maximo = maximo == null ? a.maximo() : Math.max(maximo, a.maximo());
        }
        Metadata metadata = new Metadata(contaminanteId, contaminante.codigo(), contaminante.unidad(), estacionId,
                desde, hasta, agrupacion, cantidad, minimo, maximo, promedio(suma, cantidad));
        return new Serie(metadata, serie);
    }

    @Transactional(readOnly = true)
    public Comparacion comparar(int contaminanteId, Integer estacionId, Instant aDesde, Instant aHasta,
                                Instant bDesde, Instant bHasta) {
        validarRango(aDesde, aHasta);
        validarRango(bDesde, bHasta);
        Contaminante contaminante = validarEntidades(contaminanteId, estacionId);
        List<Response> configurados = umbrales.listar(contaminanteId);
        Estadisticas a = consultarPeriodo(contaminanteId, estacionId, aDesde, aHasta, configurados);
        Estadisticas b = consultarPeriodo(contaminanteId, estacionId, bDesde, bHasta, configurados);
        BigDecimal diferencia = a.promedio() == null || b.promedio() == null ? null : b.promedio().subtract(a.promedio());
        BigDecimal variacion = diferencia == null || a.promedio().signum() == 0 ? null
                : diferencia.multiply(BigDecimal.valueOf(100)).divide(a.promedio(), PRECISION);
        return new Comparacion(contaminanteId, contaminante.codigo(), contaminante.unidad(), estacionId,
                new Periodo(aDesde, aHasta, a), new Periodo(bDesde, bHasta, b), diferencia, variacion);
    }

    private Estadisticas consultarPeriodo(int contaminanteId, Integer estacionId, Instant desde, Instant hasta,
                                           List<Response> configurados) {
        Agregado a = jdbc.queryForObject("""
                SELECT count(*) cantidad, min(valor) minimo, max(valor) maximo, sum(valor::numeric) suma
                FROM medicion WHERE contaminante_id=? AND fecha_hora>=? AND fecha_hora<=?
                """ + (estacionId == null ? "" : " AND estacion_id=?"),
                (rs, row) -> new Agregado(null, rs.getLong("cantidad"), rs.getObject("minimo", Double.class),
                        rs.getObject("maximo", Double.class), rs.getBigDecimal("suma")),
                parametros(contaminanteId, estacionId, desde, hasta).toArray());
        return estadisticas(a, contaminanteId, configurados);
    }

    private Estadisticas estadisticas(Agregado a, int contaminanteId, List<Response> configurados) {
        if (a.cantidad() == 0) return new Estadisticas(0, null, null, null, null, null);
        if (!Double.isFinite(a.minimo()) || !Double.isFinite(a.maximo())) {
            throw new IllegalStateException("Medición no finita en base de datos");
        }
        BigDecimal promedio = promedio(a.suma(), a.cantidad());
        var clasificacion = umbrales.clasificar(contaminanteId, promedio.doubleValue(), configurados);
        return new Estadisticas(a.cantidad(), a.minimo(), a.maximo(), promedio,
                clasificacion.nivel(), clasificacion.colorHex());
    }

    private BigDecimal promedio(BigDecimal suma, long cantidad) {
        return cantidad == 0 ? null : suma.divide(BigDecimal.valueOf(cantidad), PRECISION);
    }

    private void validarRango(Instant desde, Instant hasta) {
        if (desde == null || hasta == null || desde.isAfter(hasta)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }

    private Contaminante validarEntidades(int contaminanteId, Integer estacionId) {
        if (contaminanteId <= 0 || (estacionId != null && estacionId <= 0)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Contaminante c = jdbc.query("SELECT codigo, unidad FROM contaminante WHERE id=?",
                (rs, row) -> new Contaminante(rs.getString(1), rs.getString(2)), contaminanteId)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (estacionId != null && jdbc.query("SELECT id FROM estacion WHERE id=?",
                (rs, row) -> rs.getInt(1), estacionId).isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return c;
    }

    private List<Object> parametros(int contaminanteId, Integer estacionId, Instant desde, Instant hasta) {
        List<Object> params = new ArrayList<>(List.of(contaminanteId, FechasUtc.local(desde), FechasUtc.local(hasta)));
        if (estacionId != null) params.add(estacionId);
        return params;
    }
}
