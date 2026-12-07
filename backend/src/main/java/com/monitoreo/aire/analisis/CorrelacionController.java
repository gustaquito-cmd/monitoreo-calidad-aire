package com.monitoreo.aire.analisis;

import com.monitoreo.aire.analisis.CorrelacionDtos.Resultado;
import com.monitoreo.aire.tiempo.FechasUtc;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analisis")
@PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
public class CorrelacionController {
    private final CorrelacionService service;
    public CorrelacionController(CorrelacionService service) { this.service = service; }

    @GetMapping("/correlacion")
    public Resultado correlacion(@RequestParam int contaminanteId, @RequestParam(required = false) Integer estacionId,
                                @RequestParam String variable, @RequestParam String desde, @RequestParam String hasta) {
        return service.analizar(contaminanteId, estacionId, variable, FechasUtc.parse(desde), FechasUtc.parse(hasta));
    }
}
