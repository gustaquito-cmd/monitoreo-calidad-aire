package com.monitoreo.aire.analisis;

import com.monitoreo.aire.analisis.TemporalDtos.Comparacion;
import com.monitoreo.aire.analisis.TemporalDtos.Serie;
import com.monitoreo.aire.tiempo.FechasUtc;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analisis")
@PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
public class TemporalController {
    private final TemporalService service;

    public TemporalController(TemporalService service) { this.service = service; }

    @GetMapping("/temporal")
    public Serie temporal(@RequestParam int contaminanteId, @RequestParam(required = false) Integer estacionId,
                          @RequestParam String desde, @RequestParam String hasta, @RequestParam String agrupacion) {
        return service.temporal(contaminanteId, estacionId, FechasUtc.parse(desde), FechasUtc.parse(hasta), agrupacion);
    }

    @GetMapping("/comparacion")
    public Comparacion comparar(@RequestParam int contaminanteId, @RequestParam(required = false) Integer estacionId,
                                @RequestParam String periodoADesde, @RequestParam String periodoAHasta,
                                @RequestParam String periodoBDesde, @RequestParam String periodoBHasta) {
        return service.comparar(contaminanteId, estacionId, FechasUtc.parse(periodoADesde),
                FechasUtc.parse(periodoAHasta), FechasUtc.parse(periodoBDesde), FechasUtc.parse(periodoBHasta));
    }
}
