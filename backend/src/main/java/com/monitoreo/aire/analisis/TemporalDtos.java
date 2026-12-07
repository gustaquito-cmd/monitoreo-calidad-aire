package com.monitoreo.aire.analisis;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class TemporalDtos {
    private TemporalDtos() {}

    public record Estadisticas(long cantidad, Double minimo, Double maximo, BigDecimal promedio,
                               String clasificacion, String colorHex) {}
    public record Punto(Instant inicioPeriodo, long cantidadMediciones, Double minimo, Double maximo,
                        BigDecimal promedio, String clasificacion, String colorHex) {}
    public record Metadata(int contaminanteId, String contaminanteCodigo, String unidad, Integer estacionId,
                           Instant desde, Instant hasta, String agrupacion, long cantidadTotal,
                           Double minimo, Double maximo, BigDecimal promedio) {}
    public record Serie(Metadata metadata, List<Punto> serie) {}
    public record Periodo(Instant desde, Instant hasta, Estadisticas estadisticas) {}
    public record Comparacion(int contaminanteId, String contaminanteCodigo, String unidad, Integer estacionId,
                              Periodo periodoA, Periodo periodoB, BigDecimal diferenciaPromedio,
                              BigDecimal variacionPorcentual) {}
}
