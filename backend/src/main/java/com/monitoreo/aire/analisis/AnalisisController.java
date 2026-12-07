package com.monitoreo.aire.analisis;

import com.monitoreo.aire.analisis.AnalisisDtos.Resultado;
import com.monitoreo.aire.tiempo.FechasUtc;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analisis")
public class AnalisisController {
    private final AnalisisService service;
    public AnalisisController(AnalisisService service) { this.service = service; }

    @GetMapping("/mediciones")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public Resultado consultar(@RequestParam(required = false) Integer contaminanteId, @RequestParam(required = false) String desde,
                               @RequestParam(required = false) String hasta) {
        return service.consultar(contaminanteId, FechasUtc.parse(desde), FechasUtc.parse(hasta));
    }
}
