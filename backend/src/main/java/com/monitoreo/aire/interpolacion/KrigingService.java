package com.monitoreo.aire.interpolacion;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.monitoreo.aire.interpolacion.IdwDtos.Estacion;
import com.monitoreo.aire.interpolacion.IdwService.Punto;
import com.monitoreo.aire.interpolacion.KrigingDtos.Celda;
import com.monitoreo.aire.interpolacion.KrigingDtos.Metadata;
import com.monitoreo.aire.interpolacion.KrigingDtos.Resultado;
import com.monitoreo.aire.umbrales.UmbralService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class KrigingService {
    private static final int MAX_UBICACIONES = 100;
    private record Coordenada(double latitud, double longitud) {}
    private final IdwService espacial;
    private final UmbralService umbrales;

    public KrigingService(IdwService espacial, UmbralService umbrales) {
        this.espacial = espacial;
        this.umbrales = umbrales;
    }

    @Transactional(readOnly = true)
    public Resultado consultar(int zonaId, int contaminanteId, Instant desde, Instant hasta,
                               int resolucion, String modeloVariograma) {
        if (zonaId <= 0 || contaminanteId <= 0 || desde == null || hasta == null || desde.isAfter(hasta)
                || resolucion < 10 || resolucion > 80 || modeloVariograma == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        KrigingMatematica.Modelo modelo;
        try {
            modelo = KrigingMatematica.Modelo.valueOf(modeloVariograma);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Modelo de variograma inválido.", ex);
        }
        var datos = espacial.cargar(zonaId, contaminanteId, desde, hasta);
        var puntos = agrupar(datos.estaciones());
        if (puntos.size() > MAX_UBICACIONES)
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Kriging admite hasta 100 ubicaciones distintas; restringe los filtros.");
        var calculo = new KrigingMatematica(puntos, modelo);
        var configurados = umbrales.listar(contaminanteId);
        List<Celda> celdas = new ArrayList<>();
        for (var area : IdwService.areas(datos.cobertura(), resolucion)) {
            var prediccion = calculo.estimar(area.latitud(), area.longitud());
            var clasificacion = umbrales.clasificar(contaminanteId, prediccion.valor(), configurados);
            celdas.add(new Celda(area.latitud(), area.longitud(), prediccion.valor(), prediccion.varianza(),
                    clasificacion.nivel(), clasificacion.colorHex() == null ? "#666666" : clasificacion.colorHex(),
                    area.geometria()));
        }
        var v = calculo.variograma();
        Metadata metadata = new Metadata(zonaId, datos.zona().nombre(), contaminanteId,
                datos.contaminante().codigo(), datos.contaminante().unidad(), desde, hasta, modelo.name(),
                v.nugget(), v.sill(), v.range(), resolucion, datos.estaciones().size(), celdas.size());
        return new Resultado("ESTIMADO_KRIGING", "Estimación Kriging para el periodo seleccionado",
                metadata, datos.estaciones(), celdas, configurados);
    }

    private static List<Punto> agrupar(List<Estacion> estaciones) {
        Map<Coordenada, List<Double>> grupos = new LinkedHashMap<>();
        for (Estacion e : estaciones) {
            Coordenada coordenada = new Coordenada(e.latitud() == 0 ? 0 : e.latitud(),
                    e.longitud() == 0 ? 0 : e.longitud());
            grupos.computeIfAbsent(coordenada, k -> new ArrayList<>()).add(e.valorRepresentativo());
        }
        return grupos.entrySet().stream().map(e -> new Punto(e.getKey().latitud(), e.getKey().longitud(),
                e.getValue().stream().mapToDouble(Double::doubleValue).average().orElseThrow())).toList();
    }
}
