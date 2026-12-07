package com.monitoreo.aire.interpolacion;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.monitoreo.aire.interpolacion.IdwDtos.Celda;
import com.monitoreo.aire.interpolacion.IdwDtos.Estacion;
import com.monitoreo.aire.interpolacion.IdwDtos.Metadata;
import com.monitoreo.aire.interpolacion.IdwDtos.Resultado;
import com.monitoreo.aire.tiempo.FechasUtc;
import com.monitoreo.aire.umbrales.UmbralService;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.io.ParseException;
import org.locationtech.jts.io.WKBReader;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class IdwService {
    private static final String SIN_COBERTURA =
            "No hay suficientes estaciones espacialmente distribuidas para realizar la interpolación.";
    private static final GeometryFactory GEOMETRY = new GeometryFactory();
    private final JdbcTemplate jdbc;
    private final UmbralService umbrales;

    public IdwService(JdbcTemplate jdbc, UmbralService umbrales) {
        this.jdbc = jdbc;
        this.umbrales = umbrales;
    }

    record Zona(String nombre) {}
    record Contaminante(String codigo, String unidad) {}
    private record Coordenada(double latitud, double longitud) {}
    record Punto(double latitud, double longitud, double valor) {}
    record Datos(Zona zona, Contaminante contaminante, List<Estacion> estaciones, List<Punto> puntos,
                 Geometry cobertura) {}
    record AreaCelda(double latitud, double longitud, List<List<List<List<Double>>>> geometria) {}

    @Transactional(readOnly = true)
    public Resultado consultar(int zonaId, int contaminanteId, Instant desde, Instant hasta,
                               double potencia, int resolucion) {
        if (zonaId <= 0 || contaminanteId <= 0 || desde == null || hasta == null || desde.isAfter(hasta)
                || !Double.isFinite(potencia) || potencia < 1 || potencia > 5 || resolucion < 10 || resolucion > 80) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Datos datos = cargar(zonaId, contaminanteId, desde, hasta);
        var configurados = umbrales.listar(contaminanteId);
        Envelope bounds = datos.cobertura().getEnvelopeInternal();
        double dx = bounds.getWidth() / resolucion;
        double dy = bounds.getHeight() / resolucion;
        List<Celda> celdas = new ArrayList<>();
        for (int x = 0; x < resolucion; x++) {
            for (int y = 0; y < resolucion; y++) {
                double oeste = bounds.getMinX() + x * dx, sur = bounds.getMinY() + y * dy;
                Geometry recorte = datos.cobertura().intersection(GEOMETRY.toGeometry(new Envelope(oeste, oeste + dx, sur, sur + dy)));
                if (recorte.isEmpty() || recorte.getDimension() != 2 || recorte.getArea() == 0) continue;
                Coordinate centro = recorte.getInteriorPoint().getCoordinate();
                double valor = estimar(centro.y, centro.x, datos.puntos(), potencia);
                var clasificacion = umbrales.clasificar(contaminanteId, valor, configurados);
                List<List<List<List<Double>>>> geometria = new ArrayList<>();
                agregarPoligonos(recorte, geometria);
                celdas.add(new Celda(centro.y, centro.x, valor, clasificacion.nivel(),
                        clasificacion.colorHex() == null ? "#666666" : clasificacion.colorHex(), geometria));
            }
        }
        double min = celdas.stream().mapToDouble(Celda::valorEstimado).min().orElseThrow();
        double max = celdas.stream().mapToDouble(Celda::valorEstimado).max().orElseThrow();
        double promedio = celdas.stream().mapToDouble(Celda::valorEstimado).average().orElseThrow();
        Metadata metadata = new Metadata(zonaId, datos.zona().nombre(), contaminanteId, datos.contaminante().codigo(),
                datos.contaminante().unidad(), desde, hasta, potencia, resolucion, datos.estaciones().size(), celdas.size(),
                min, max, promedio);
        return new Resultado("ESTIMADO_IDW", "Promedio espacial estimado para el periodo seleccionado",
                metadata, datos.estaciones(), celdas, configurados);
    }

    Datos cargar(int zonaId, int contaminanteId, Instant desde, Instant hasta) {
        Zona zona = jdbc.query("SELECT nombre FROM zona_estudio WHERE id=?",
                (rs, row) -> new Zona(rs.getString(1)), zonaId).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Contaminante contaminante = jdbc.query("SELECT codigo, unidad FROM contaminante WHERE id=?",
                (rs, row) -> new Contaminante(rs.getString(1), rs.getString(2)), contaminanteId).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var inicio = FechasUtc.local(desde);
        var fin = FechasUtc.local(hasta);
        List<Estacion> estaciones = jdbc.query("""
                SELECT e.id, e.codigo, e.nombre, ST_Y(e.ubicacion) latitud, ST_X(e.ubicacion) longitud,
                       avg(m.valor) valor
                FROM estacion e JOIN zona_estudio z ON z.id=?
                JOIN medicion m ON m.estacion_id=e.id
                WHERE ST_Covers(z.poligono,e.ubicacion) AND m.contaminante_id=?
                  AND m.fecha_hora>=? AND m.fecha_hora<=?
                GROUP BY e.id ORDER BY e.id
                """, (rs, row) -> {
            double valor = rs.getDouble("valor");
            if (!Double.isFinite(valor)) throw new IllegalStateException("Promedio de estación no finito");
            return new Estacion(rs.getInt("id"), rs.getString("codigo"), rs.getString("nombre"),
                    rs.getDouble("latitud"), rs.getDouble("longitud"), valor);
        }, zonaId, contaminanteId, inicio, fin);

        Map<Coordenada, List<Double>> grupos = new LinkedHashMap<>();
        for (Estacion e : estaciones) {
            grupos.computeIfAbsent(new Coordenada(e.latitud(), e.longitud()), k -> new ArrayList<>())
                    .add(e.valorRepresentativo());
        }
        if (grupos.size() < 3) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, SIN_COBERTURA);
        List<Punto> puntos = grupos.entrySet().stream().map(e ->
                new Punto(e.getKey().latitud(), e.getKey().longitud(),
                        e.getValue().stream().mapToDouble(Double::doubleValue).average().orElseThrow())).toList();

        byte[] wkb = jdbc.queryForObject("""
                SELECT ST_AsBinary(ST_Intersection(z.poligono, ST_ConvexHull(ST_Collect(e.ubicacion))))
                FROM zona_estudio z JOIN estacion e ON ST_Covers(z.poligono,e.ubicacion)
                WHERE z.id=? AND EXISTS (
                  SELECT 1 FROM medicion m WHERE m.estacion_id=e.id AND m.contaminante_id=?
                    AND m.fecha_hora>=? AND m.fecha_hora<=?
                ) GROUP BY z.poligono
                """, byte[].class, zonaId, contaminanteId, inicio, fin);
        Geometry cobertura;
        try {
            cobertura = new WKBReader(GEOMETRY).read(wkb);
        } catch (ParseException ex) {
            throw new IllegalStateException("Geometría de cobertura inválida", ex);
        }
        if (cobertura.isEmpty() || cobertura.getDimension() != 2 || cobertura.getArea() <= 0) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, SIN_COBERTURA);
        }
        return new Datos(zona, contaminante, estaciones, puntos, cobertura);
    }

    static List<AreaCelda> areas(Geometry cobertura, int resolucion) {
        Envelope bounds = cobertura.getEnvelopeInternal();
        double dx = bounds.getWidth() / resolucion;
        double dy = bounds.getHeight() / resolucion;
        List<AreaCelda> celdas = new ArrayList<>();
        for (int x = 0; x < resolucion; x++) {
            for (int y = 0; y < resolucion; y++) {
                double oeste = bounds.getMinX() + x * dx, sur = bounds.getMinY() + y * dy;
                Geometry recorte = cobertura.intersection(GEOMETRY.toGeometry(new Envelope(oeste, oeste + dx, sur, sur + dy)));
                if (recorte.isEmpty() || recorte.getDimension() != 2 || recorte.getArea() == 0) continue;
                Coordinate centro = recorte.getInteriorPoint().getCoordinate();
                List<List<List<List<Double>>>> geometria = new ArrayList<>();
                agregarPoligonos(recorte, geometria);
                celdas.add(new AreaCelda(centro.y, centro.x, geometria));
            }
        }
        return celdas;
    }

    static double estimar(double latitud, double longitud, List<Punto> puntos, double potencia) {
        double[] distancias = new double[puntos.size()];
        double minima = Double.POSITIVE_INFINITY;
        for (int i = 0; i < puntos.size(); i++) {
            Punto p = puntos.get(i);
            distancias[i] = distancia(latitud, longitud, p.latitud(), p.longitud());
            if (distancias[i] == 0) return p.valor();
            minima = Math.min(minima, distancias[i]);
        }
        double suma = 0, pesos = 0;
        for (int i = 0; i < puntos.size(); i++) {
            double peso = Math.pow(minima / distancias[i], potencia);
            suma += peso * puntos.get(i).valor();
            pesos += peso;
        }
        return suma / pesos;
    }

    static double distancia(double lat1, double lon1, double lat2, double lon2) {
        double a = Math.toRadians(lat2 - lat1), b = Math.toRadians(lon2 - lon1);
        double h = Math.pow(Math.sin(a / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(b / 2), 2);
        return 2 * 6371000 * Math.asin(Math.sqrt(Math.min(1, h)));
    }

    private static void agregarPoligonos(Geometry g, List<List<List<List<Double>>>> salida) {
        if (g instanceof Polygon p) {
            List<List<List<Double>>> anillos = new ArrayList<>();
            anillos.add(coordenadas(p.getExteriorRing().getCoordinates()));
            for (int i = 0; i < p.getNumInteriorRing(); i++) anillos.add(coordenadas(p.getInteriorRingN(i).getCoordinates()));
            salida.add(anillos);
        } else {
            for (int i = 0; i < g.getNumGeometries(); i++) {
                Geometry parte = g.getGeometryN(i);
                if (parte != g) agregarPoligonos(parte, salida);
            }
        }
    }

    private static List<List<Double>> coordenadas(Coordinate[] puntos) {
        return java.util.Arrays.stream(puntos).map(p -> List.of(p.y, p.x)).toList();
    }
}
