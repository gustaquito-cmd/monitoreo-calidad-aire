package com.monitoreo.aire.mediciones;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import com.monitoreo.aire.estaciones.Estacion;
import com.monitoreo.aire.estaciones.EstacionRepository;
import com.monitoreo.aire.mediciones.MedicionDtos.ContaminanteResponse;
import com.monitoreo.aire.mediciones.MedicionDtos.Request;
import com.monitoreo.aire.mediciones.MedicionDtos.Response;
import com.monitoreo.aire.seguridad.Usuario;
import com.monitoreo.aire.seguridad.UsuarioRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MedicionService {
    private final MedicionRepository mediciones;
    private final ContaminanteRepository contaminantes;
    private final EstacionRepository estaciones;
    private final UsuarioRepository usuarios;

    public MedicionService(MedicionRepository mediciones, ContaminanteRepository contaminantes,
                           EstacionRepository estaciones, UsuarioRepository usuarios) {
        this.mediciones = mediciones;
        this.contaminantes = contaminantes;
        this.estaciones = estaciones;
        this.usuarios = usuarios;
    }

    @Transactional(readOnly = true)
    public List<ContaminanteResponse> contaminantes() {
        return contaminantes.findAll(Sort.by("id")).stream().map(ContaminanteResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<Response> listar(Integer estacionId, Integer contaminanteId, Instant desde, Instant hasta) {
        if ((estacionId != null && estacionId <= 0) || (contaminanteId != null && contaminanteId <= 0)
                || (desde != null && hasta != null && desde.isAfter(hasta))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Specification<Medicion> filtros = (root, query, cb) -> {
            List<Predicate> condiciones = new ArrayList<>();
            if (estacionId != null) condiciones.add(cb.equal(root.get("estacion").get("id"), estacionId));
            if (contaminanteId != null) condiciones.add(cb.equal(root.get("contaminante").get("id"), contaminanteId));
            if (desde != null) condiciones.add(cb.greaterThanOrEqualTo(root.get("fechaHora"), utc(desde)));
            if (hasta != null) condiciones.add(cb.lessThanOrEqualTo(root.get("fechaHora"), utc(hasta)));
            return cb.and(condiciones.toArray(Predicate[]::new));
        };
        return mediciones.findAll(filtros, Sort.by(Sort.Direction.DESC, "fechaHora").and(Sort.by("id")))
                .stream().map(Response::from).toList();
    }

    @Transactional(readOnly = true)
    public Response consultar(long id) { return Response.from(buscar(id)); }

    @Transactional
    public Response crear(Request request, int usuarioId) {
        Usuario usuario = usuarios.findById(usuarioId).filter(Usuario::isActivo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        Medicion medicion = new Medicion();
        medicion.setRegistradoPor(usuario);
        return guardar(medicion, request, true);
    }

    @Transactional
    public Response editar(long id, Request request) { return guardar(buscar(id), request, false); }

    @Transactional
    public Response eliminar(long id) {
        Medicion medicion = buscar(id);
        Response respuesta = Response.from(medicion);
        mediciones.delete(medicion);
        return respuesta;
    }

    private Response guardar(Medicion medicion, Request request, boolean nueva) {
        if (!Double.isFinite(request.valor()) || request.fechaHora().isAfter(Instant.now().plusSeconds(300))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Estacion estacion = estaciones.findById(request.estacionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        Contaminante contaminante = contaminantes.findById(request.contaminanteId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (nueva && !estacion.isActiva()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        medicion.actualizar(estacion, contaminante, request.valor(), utc(request.fechaHora()));
        return Response.from(mediciones.saveAndFlush(medicion));
    }

    private Medicion buscar(long id) {
        return mediciones.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static LocalDateTime utc(Instant fecha) { return LocalDateTime.ofInstant(fecha, ZoneOffset.UTC); }
}
