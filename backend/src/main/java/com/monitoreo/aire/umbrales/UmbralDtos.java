package com.monitoreo.aire.umbrales;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public class UmbralDtos {
    public record Request(@NotNull @Positive Integer contaminanteId, @NotBlank @Size(max = 30) String nivel,
                          @NotNull Double valorDesde, Double valorHasta,
                          @NotBlank @Pattern(regexp = "^#[0-9a-fA-F]{6}$") String colorHex) {}
    public record Response(Integer id, Integer contaminanteId, String nivel, double valorDesde,
                           Double valorHasta, String colorHex) {}
    public record Clasificacion(String nivel, String colorHex) {}
}
