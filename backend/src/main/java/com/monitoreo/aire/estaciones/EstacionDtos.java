package com.monitoreo.aire.estaciones;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class EstacionDtos {
    public record Request(
            @NotBlank @Size(max = 30) String codigo,
            @NotBlank @Size(max = 150) String nombre,
            String descripcion,
            @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitud,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitud,
            Double elevacion,
            @Positive Integer zonaId) {}

    public record EstadoRequest(@NotNull Boolean activa) {}

    public record Response(Integer id, String codigo, String nombre, String descripcion,
                           double latitud, double longitud, Double elevacion, boolean activa, Integer zonaId) {
        static Response from(Estacion estacion) {
            return new Response(estacion.getId(), estacion.getCodigo(), estacion.getNombre(),
                    estacion.getDescripcion(), estacion.getUbicacion().getY(), estacion.getUbicacion().getX(),
                    estacion.getElevacion(), estacion.isActiva(), estacion.getZonaId());
        }
    }
}
