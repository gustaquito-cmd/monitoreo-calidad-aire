package com.monitoreo.aire.interpolacion;

import java.time.Instant;
import java.util.List;
import com.monitoreo.aire.umbrales.UmbralDtos.Response;

public final class IdwDtos {
    private IdwDtos() {}

    public record Estacion(int estacionId, String codigo, String nombre, double latitud, double longitud,
                           double valorRepresentativo) {}
    public record Celda(double latitud, double longitud, double valorEstimado, String clasificacion,
                        String colorHex, List<List<List<List<Double>>>> geometria) {}
    public record Metadata(int zonaId, String zonaNombre, int contaminanteId, String contaminanteCodigo,
                           String unidad, Instant desde, Instant hasta, double potencia, int resolucion,
                           int estacionesUtilizadas, int puntosGenerados, double minimo, double maximo,
                           double promedio) {}
    public record Resultado(String tipo, String descripcion, Metadata metadata, List<Estacion> stations,
                            List<Celda> grid, List<Response> umbrales) {}
}
