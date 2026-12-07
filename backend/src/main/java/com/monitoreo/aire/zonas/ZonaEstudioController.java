package com.monitoreo.aire.zonas;

import java.util.List;
import com.monitoreo.aire.zonas.ZonaEstudioDtos.Estacion;
import com.monitoreo.aire.zonas.ZonaEstudioDtos.Request;
import com.monitoreo.aire.zonas.ZonaEstudioDtos.Response;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/zonas")
public class ZonaEstudioController {
    private final ZonaEstudioService service;
    public ZonaEstudioController(ZonaEstudioService service) { this.service = service; }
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
    public Response editar(@PathVariable int id, @Valid @RequestBody Request request) { return service.editar(id, request); }
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Response eliminar(@PathVariable int id) { return service.eliminar(id); }
    @GetMapping("/{id}/estaciones")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public List<Estacion> asociadas(@PathVariable int id) { return service.estaciones(id, false); }
    @GetMapping("/{id}/estaciones-dentro")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public List<Estacion> dentro(@PathVariable int id) { return service.estaciones(id, true); }
}
