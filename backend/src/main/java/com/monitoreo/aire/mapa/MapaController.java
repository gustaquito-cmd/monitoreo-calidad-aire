package com.monitoreo.aire.mapa;

import java.util.List;
import com.monitoreo.aire.mapa.MapaDtos.Estacion;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mapa")
public class MapaController {
    private final MapaRepository mapa;

    public MapaController(MapaRepository mapa) { this.mapa = mapa; }

    @GetMapping("/estaciones")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public List<Estacion> estaciones() { return mapa.listar(); }
}
