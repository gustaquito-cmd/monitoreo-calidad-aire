package com.monitoreo.aire.interpolacion;

import java.time.Instant;
import java.util.List;
import com.monitoreo.aire.umbrales.UmbralDtos.Response;

public final class KrigingDtos {
    private KrigingDtos() {}
    public record Celda(double latitud, double longitud, double valorEstimado, double varianzaKriging,
                        String clasificacion, String colorHex, List<List<List<List<Double>>>> geometria) {}
    public record Metadata(int zonaId, String zonaNombre, int contaminanteId, String contaminanteCodigo,
                           String unidad, Instant desde, Instant hasta, String modeloVariograma,
                           double nugget, double sill, double range, int resolucion,
                           int estacionesUtilizadas, int celdasGeneradas) {}
    public record Resultado(String tipo, String descripcion, Metadata metadata, List<IdwDtos.Estacion> stations,
                            List<Celda> grid, List<Response> umbrales) {}
}
