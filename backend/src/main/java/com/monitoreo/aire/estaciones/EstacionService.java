package com.monitoreo.aire.estaciones;

import java.util.List;
import com.monitoreo.aire.estaciones.EstacionDtos.Request;
import com.monitoreo.aire.estaciones.EstacionDtos.Response;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EstacionService {
    private static final GeometryFactory GEOMETRY = new GeometryFactory(new PrecisionModel(), 4326);
    private final EstacionRepository estaciones;
    private final JdbcTemplate jdbc;

    public EstacionService(EstacionRepository estaciones, JdbcTemplate jdbc) {
        this.estaciones = estaciones;
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<Response> listar() {
        return estaciones.findAll().stream().map(Response::from).toList();
    }

    @Transactional(readOnly = true)
    public Response consultar(int id) {
        return Response.from(buscar(id));
    }

    @Transactional
    public Response crear(Request request) {
        return guardar(new Estacion(), request);
    }

    @Transactional
    public Response editar(int id, Request request) {
        return guardar(buscar(id), request);
    }

    @Transactional
    public Response cambiarEstado(int id, boolean activa) {
        Estacion estacion = buscar(id);
        estacion.setActiva(activa);
        return Response.from(estaciones.saveAndFlush(estacion));
    }

    private Response guardar(Estacion estacion, Request request) {
        if (!Double.isFinite(request.latitud()) || !Double.isFinite(request.longitud())
                || (request.elevacion() != null && !Double.isFinite(request.elevacion()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        String codigo = request.codigo().trim();
        boolean duplicado = estacion.getId() == null ? estaciones.existsByCodigo(codigo)
                : estaciones.existsByCodigoAndIdNot(codigo, estacion.getId());
        if (duplicado) throw new CodigoDuplicadoException();
        if (request.zonaId() != null && !Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM zona_estudio WHERE id = ?)", Boolean.class, request.zonaId()))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        estacion.actualizar(codigo, request.nombre().trim(), request.descripcion(),
                GEOMETRY.createPoint(new Coordinate(request.longitud(), request.latitud())),
                request.elevacion(), request.zonaId());
        try {
            return Response.from(estaciones.saveAndFlush(estacion));
        } catch (DataIntegrityViolationException ex) {
            if (ex.getCause() instanceof org.hibernate.exception.ConstraintViolationException violation
                    && "estacion_codigo_key".equals(violation.getConstraintName())) {
                throw new CodigoDuplicadoException();
            }
            throw ex;
        }
    }

    private Estacion buscar(int id) {
        return estaciones.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
