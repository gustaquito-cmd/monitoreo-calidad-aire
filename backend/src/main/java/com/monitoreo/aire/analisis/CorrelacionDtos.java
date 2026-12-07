package com.monitoreo.aire.analisis;

import java.time.Instant;
import java.util.List;

public final class CorrelacionDtos {
    private CorrelacionDtos() {}

    public record Contaminante(int id, String codigo, String unidad) {}
    public record Punto(int estacionId, String estacion, Instant horaUtc, double variable,
                        double concentracion, Double direccionViento) {}
    public record Resultado(Contaminante contaminante, String variable, Instant desde, Instant hasta,
                            Integer estacionId, int pares, double coeficientePearson, String direccion,
                            String intensidad, double mediaContaminante, double mediaVariable,
                            double desviacionContaminante, double desviacionVariable, List<Punto> puntos) {}
}
