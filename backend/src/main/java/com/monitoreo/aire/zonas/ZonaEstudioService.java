package com.monitoreo.aire.zonas;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import com.monitoreo.aire.zonas.ZonaEstudioDtos.Estacion;
import com.monitoreo.aire.zonas.ZonaEstudioDtos.Geometria;
import com.monitoreo.aire.zonas.ZonaEstudioDtos.Request;
import com.monitoreo.aire.zonas.ZonaEstudioDtos.Response;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ZonaEstudioService {
    private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), 4326);
    private final ZonaEstudioRepository zonas;
    private final JdbcTemplate jdbc;

    public ZonaEstudioService(ZonaEstudioRepository zonas, JdbcTemplate jdbc) {
        this.zonas = zonas;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<Response> listar() {
        Map<Integer, Long> counts = jdbc.query("SELECT zona_id, count(*) AS cantidad FROM estacion WHERE zona_id IS NOT NULL GROUP BY zona_id",
                (rs, row) -> Map.entry(rs.getInt("zona_id"), rs.getLong("cantidad")))
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        return zonas.findAll().stream().map(z -> respuesta(z, counts.getOrDefault(z.getId(), 0L))).toList();
    }

    @Transactional(readOnly = true)
    public Response consultar(int id) { return respuesta(buscar(id), contar(id)); }

    @Transactional
    public Response crear(Request request) { return guardar(new ZonaEstudio(), request); }

    public void validarGeometria(Geometria geometria) { poligono(geometria); }

    @Transactional
    public Response editar(int id, Request request) { return guardar(buscar(id), request); }

    @Transactional
    public Response eliminar(int id) {
        ZonaEstudio zona = buscar(id);
        Response response = respuesta(zona, contar(id));
        try {
            zonas.delete(zona);
            zonas.flush();
        } catch (DataIntegrityViolationException ex) {
            if (ex.getCause() instanceof org.hibernate.exception.ConstraintViolationException violation
                    && ("estacion_zona_id_fkey".equals(violation.getConstraintName())
                    || "capa_terreno_zona_id_fkey".equals(violation.getConstraintName()))) {
                throw new ZonaEnUsoException();
            }
            throw ex;
        }
        return response;
    }

    @Transactional(readOnly = true)
    public List<Estacion> estaciones(int id, boolean dentro) {
        buscar(id);
        String sql = dentro
                ? "SELECT e.* FROM estacion e JOIN zona_estudio z ON z.id = ? WHERE ST_Covers(z.poligono, e.ubicacion)"
                : "SELECT e.* FROM estacion e WHERE e.zona_id = ?";
        sql = "SELECT s.id, s.codigo, s.nombre, ST_Y(s.ubicacion) AS latitud, ST_X(s.ubicacion) AS longitud, s.activa, s.zona_id FROM (" + sql + ") s ORDER BY s.id";
        return jdbc.query(sql, (rs, row) -> new Estacion(rs.getInt("id"), rs.getString("codigo"),
                rs.getString("nombre"), rs.getDouble("latitud"), rs.getDouble("longitud"),
                rs.getBoolean("activa"), rs.getObject("zona_id", Integer.class)), id);
    }

    private Response guardar(ZonaEstudio zona, Request request) {
        Polygon polygon = poligono(request.geometria());
        zona.actualizar(request.nombre().trim(), request.descripcion(), polygon);
        ZonaEstudio guardada = zonas.saveAndFlush(zona);
        return respuesta(guardada, contar(guardada.getId()));
    }

    private Polygon poligono(Geometria geometria) {
        if (!"Polygon".equals(geometria.type()) || geometria.coordinates() == null || geometria.coordinates().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        List<LinearRing> rings = new ArrayList<>();
        for (List<List<Double>> ring : geometria.coordinates()) {
            if (ring == null || ring.size() < 4) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            Coordinate[] coords = new Coordinate[ring.size()];
            for (int i = 0; i < ring.size(); i++) {
                List<Double> point = ring.get(i);
                if (point == null || point.size() != 2 || point.get(0) == null || point.get(1) == null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
                }
                double lon = point.get(0), lat = point.get(1);
                if (!Double.isFinite(lon) || !Double.isFinite(lat) || lon < -180 || lon > 180 || lat < -90 || lat > 90) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
                }
                coords[i] = new Coordinate(lon, lat);
            }
            if (!coords[0].equals2D(coords[coords.length - 1])) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
            rings.add(GEOMETRY.createLinearRing(coords));
        }
        Polygon polygon = GEOMETRY.createPolygon(rings.get(0), rings.subList(1, rings.size()).toArray(LinearRing[]::new));
        if (polygon.isEmpty() || !polygon.isValid()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return polygon;
    }

    private ZonaEstudio buscar(int id) {
        return zonas.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private long contar(int id) {
        return jdbc.queryForObject("SELECT count(*) FROM estacion WHERE zona_id = ?", Long.class, id);
    }

    private Response respuesta(ZonaEstudio zona, long cantidad) {
        Polygon polygon = zona.getPoligono();
        List<List<List<Double>>> rings = new ArrayList<>();
        rings.add(coordenadas(polygon.getExteriorRing().getCoordinates()));
        for (int i = 0; i < polygon.getNumInteriorRing(); i++) rings.add(coordenadas(polygon.getInteriorRingN(i).getCoordinates()));
        return new Response(zona.getId(), zona.getNombre(), zona.getDescripcion(), new Geometria("Polygon", rings), cantidad);
    }

    private List<List<Double>> coordenadas(Coordinate[] coordinates) {
        return java.util.Arrays.stream(coordinates).map(c -> List.of(c.x, c.y)).toList();
    }
}
