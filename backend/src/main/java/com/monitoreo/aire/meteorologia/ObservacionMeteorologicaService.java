package com.monitoreo.aire.meteorologia;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import com.monitoreo.aire.estaciones.Estacion;
import com.monitoreo.aire.estaciones.EstacionRepository;
import com.monitoreo.aire.meteorologia.ObservacionMeteorologicaDtos.Request;
import com.monitoreo.aire.meteorologia.ObservacionMeteorologicaDtos.Response;
import com.monitoreo.aire.tiempo.FechasUtc;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ObservacionMeteorologicaService {
    private final ObservacionMeteorologicaRepository observaciones;
    private final EstacionRepository estaciones;

    public ObservacionMeteorologicaService(ObservacionMeteorologicaRepository observaciones, EstacionRepository estaciones) {
        this.observaciones = observaciones;
        this.estaciones = estaciones;
    }

    @Transactional(readOnly = true)
    public List<Response> listar(Integer estacionId, Instant desde, Instant hasta) {
        if ((estacionId != null && estacionId <= 0) || (desde != null && hasta != null && desde.isAfter(hasta))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Specification<ObservacionMeteorologica> filtros = (root, query, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            if (estacionId != null) condiciones.add(cb.equal(root.get("estacion").get("id"), estacionId));
            if (desde != null) condiciones.add(cb.greaterThanOrEqualTo(root.get("fechaHora"), FechasUtc.local(desde)));
            if (hasta != null) condiciones.add(cb.lessThanOrEqualTo(root.get("fechaHora"), FechasUtc.local(hasta)));
            return cb.and(condiciones.toArray(Predicate[]::new));
        };
        return observaciones.findAll(filtros, Sort.by(Sort.Direction.DESC, "fechaHora").and(Sort.by("id")))
                .stream().map(Response::from).toList();
    }

    @Transactional(readOnly = true)
    public Response consultar(long id) { return Response.from(buscar(id)); }

    @Transactional
    public Response crear(Request request) { return guardar(new ObservacionMeteorologica(), request, true); }

    @Transactional
    public Response editar(long id, Request request) { return guardar(buscar(id), request, false); }

    @Transactional
    public Response eliminar(long id) {
        ObservacionMeteorologica observacion = buscar(id);
        Response respuesta = Response.from(observacion);
        observaciones.delete(observacion);
        return respuesta;
    }

    private Response guardar(ObservacionMeteorologica observacion, Request request, boolean nueva) {
        Double temperatura = request.temperatura();
        Double velocidad = request.velocidadViento();
        Double direccion = request.direccionViento();
        if ((temperatura == null && velocidad == null && direccion == null)
                || (temperatura != null && !Double.isFinite(temperatura))
                || (velocidad != null && (!Double.isFinite(velocidad) || velocidad < 0))
                || (direccion != null && (!Double.isFinite(direccion) || direccion < 0 || direccion > 360))
                || FechasUtc.fueraDeTolerancia(request.fechaHora())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Estacion estacion = estaciones.findById(request.estacionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (nueva && !estacion.isActiva()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        observacion.actualizar(estacion, temperatura, velocidad, direccion, FechasUtc.local(request.fechaHora()));
        return Response.from(observaciones.saveAndFlush(observacion));
    }

    private ObservacionMeteorologica buscar(long id) {
        return observaciones.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
