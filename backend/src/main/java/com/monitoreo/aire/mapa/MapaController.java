package com.monitoreo.aire.mapa;

import java.util.List;
import com.monitoreo.aire.mapa.MapaDtos.Estacion;
import com.monitoreo.aire.mapa.MapaDtos.Medicion;
import com.monitoreo.aire.umbrales.UmbralService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mapa")
public class MapaController {
    private final MapaRepository mapa;
    private final UmbralService umbrales;

    public MapaController(MapaRepository mapa, UmbralService umbrales) { this.mapa = mapa; this.umbrales = umbrales; }

    @GetMapping("/estaciones")
    @PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
    public List<Estacion> estaciones() {
        var configurados = umbrales.listar(null);
        return mapa.listar().stream().map(e -> {
            Medicion m = e.ultimaMedicion();
            Medicion clasificada = m == null ? null : new Medicion(m.contaminanteId(), m.contaminante(), m.valor(),
                    m.unidad(), m.fechaHora(), umbrales.clasificar(m.contaminanteId(), m.valor(), configurados));
            return new Estacion(e.id(), e.nombre(), e.codigo(), e.latitud(), e.longitud(),
                    e.elevacion(), e.activa(), clasificada, e.ultimaMeteorologia());
        }).toList();
    }
}
