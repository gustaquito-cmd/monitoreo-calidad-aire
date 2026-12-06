package com.monitoreo.aire.estaciones;

import java.util.List;
import com.monitoreo.aire.estaciones.EstacionDtos.EstadoRequest;
import com.monitoreo.aire.estaciones.EstacionDtos.Request;
import com.monitoreo.aire.estaciones.EstacionDtos.Response;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/estaciones")
public class EstacionController {
    private final EstacionService service;

    public EstacionController(EstacionService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public List<Response> listar() { return service.listar(); }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public Response consultar(@PathVariable int id) { return service.consultar(id); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO')")
    public Response crear(@Valid @RequestBody Request request) { return service.crear(request); }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO')")
    public Response editar(@PathVariable int id, @Valid @RequestBody Request request) {
        return service.editar(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Response desactivar(@PathVariable int id) { return service.cambiarEstado(id, false); }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasRole('ADMIN')")
    public Response estado(@PathVariable int id, @Valid @RequestBody EstadoRequest request) {
        return service.cambiarEstado(id, request.activa());
    }
}
