package com.monitoreo.aire.meteorologia;

import java.util.List;
import com.monitoreo.aire.meteorologia.ObservacionMeteorologicaDtos.Request;
import com.monitoreo.aire.meteorologia.ObservacionMeteorologicaDtos.Response;
import com.monitoreo.aire.tiempo.FechasUtc;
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
@RequestMapping("/api/meteorologia")
public class ObservacionMeteorologicaController {
    private final ObservacionMeteorologicaService service;

    public ObservacionMeteorologicaController(ObservacionMeteorologicaService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public List<Response> listar(@RequestParam(required = false) Integer estacionId,
                                 @RequestParam(required = false) String desde,
                                 @RequestParam(required = false) String hasta) {
        return service.listar(estacionId, FechasUtc.parse(desde), FechasUtc.parse(hasta));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public Response consultar(@PathVariable long id) { return service.consultar(id); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO')")
    public Response crear(@Valid @RequestBody Request request) { return service.crear(request); }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO')")
    public Response editar(@PathVariable long id, @Valid @RequestBody Request request) {
        return service.editar(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Response eliminar(@PathVariable long id) { return service.eliminar(id); }
}
