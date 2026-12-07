package com.monitoreo.aire.mapa;

import java.time.Instant;

public class MapaDtos {
    public record Medicion(String contaminante, double valor, String unidad, Instant fechaHora) {}
    public record Meteorologia(Double temperatura, Double velocidadViento, Double direccionViento, Instant fechaHora) {}
    public record Estacion(Integer id, String nombre, String codigo, double latitud, double longitud,
                           Double elevacion, boolean activa, Medicion ultimaMedicion, Meteorologia ultimaMeteorologia) {}
}
