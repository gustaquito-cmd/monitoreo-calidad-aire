package com.monitoreo.aire.umbrales;

import java.util.List;
import com.monitoreo.aire.umbrales.UmbralDtos.Request;
import com.monitoreo.aire.umbrales.UmbralDtos.Response;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/umbrales")
public class UmbralController {
    private final UmbralService service;
    public UmbralController(UmbralService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public List<Response> listar(@RequestParam(required = false) Integer contaminanteId) {
        return service.listar(contaminanteId);
    }
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public Response consultar(@PathVariable int id) { return service.consultar(id); }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public Response crear(@Valid @RequestBody Request request) { return service.crear(request); }
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Response editar(@PathVariable int id, @Valid @RequestBody Request request) { return service.editar(id, request); }
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Response eliminar(@PathVariable int id) { return service.eliminar(id); }
}
