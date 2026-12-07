package com.monitoreo.aire.mapa;

import java.time.Instant;
import com.monitoreo.aire.umbrales.UmbralDtos.Clasificacion;

public class MapaDtos {
    public record Medicion(Integer contaminanteId, String contaminante, double valor, String unidad,
                           Instant fechaHora, Clasificacion clasificacion) {}
    public record Meteorologia(Double temperatura, Double velocidadViento, Double direccionViento, Instant fechaHora) {}
    public record Estacion(Integer id, String nombre, String codigo, double latitud, double longitud,
                           Double elevacion, boolean activa, Medicion ultimaMedicion, Meteorologia ultimaMeteorologia) {}
}
