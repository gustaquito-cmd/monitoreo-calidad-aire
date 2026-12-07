package com.monitoreo.aire.mediciones;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import com.monitoreo.aire.mediciones.MedicionDtos.ContaminanteResponse;
import com.monitoreo.aire.mediciones.MedicionDtos.Request;
import com.monitoreo.aire.mediciones.MedicionDtos.Response;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class MedicionController {
    private final MedicionService service;

    public MedicionController(MedicionService service) { this.service = service; }

    @GetMapping("/api/contaminantes")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public List<ContaminanteResponse> contaminantes() { return service.contaminantes(); }

    @GetMapping("/api/mediciones")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public List<Response> listar(@RequestParam(required = false) Integer estacionId,
                                 @RequestParam(required = false) Integer contaminanteId,
                                 @RequestParam(required = false) String desde,
                                 @RequestParam(required = false) String hasta) {
        return service.listar(estacionId, contaminanteId, fecha(desde), fecha(hasta));
    }

    @GetMapping("/api/mediciones/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public Response consultar(@PathVariable long id) { return service.consultar(id); }

    @PostMapping("/api/mediciones")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO')")
    public Response crear(@Valid @RequestBody Request request, Authentication authentication) {
        return service.crear(request, Integer.parseInt(authentication.getName()));
    }

    @PutMapping("/api/mediciones/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO')")
    public Response editar(@PathVariable long id, @Valid @RequestBody Request request) {
        return service.editar(id, request);
    }

    @DeleteMapping("/api/mediciones/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Response eliminar(@PathVariable long id) { return service.eliminar(id); }

    private static Instant fecha(String valor) {
        if (valor == null) return null;
        try {
            return Instant.parse(valor);
        } catch (DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }
}
