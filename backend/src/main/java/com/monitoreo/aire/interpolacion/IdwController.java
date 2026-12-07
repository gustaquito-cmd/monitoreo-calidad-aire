package com.monitoreo.aire.interpolacion;

import com.monitoreo.aire.interpolacion.IdwDtos.Resultado;
import com.monitoreo.aire.tiempo.FechasUtc;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/interpolacion")
public class IdwController {
    private final IdwService service;

    public IdwController(IdwService service) { this.service = service; }

    @GetMapping("/idw")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public Resultado consultar(@RequestParam int zonaId, @RequestParam int contaminanteId,
                               @RequestParam String desde, @RequestParam String hasta,
                               @RequestParam(defaultValue = "2") double potencia,
                               @RequestParam(defaultValue = "30") int resolucion) {
        return service.consultar(zonaId, contaminanteId, FechasUtc.parse(desde), FechasUtc.parse(hasta),
                potencia, resolucion);
    }
}
