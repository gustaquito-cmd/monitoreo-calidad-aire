package com.monitoreo.aire.zonas;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class ZonaEstudioDtos {
    public record Geometria(@NotBlank String type, @NotNull List<List<List<Double>>> coordinates) {}
    public record Request(@NotBlank @Size(max = 150) String nombre, String descripcion,
                          @NotNull @Valid Geometria geometria) {}
    public record Response(Integer id, String nombre, String descripcion, Geometria geometria,
                           long cantidadEstaciones) {}
    public record Estacion(Integer id, String codigo, String nombre, double latitud, double longitud,
                           boolean activa, Integer zonaId) {}
}
