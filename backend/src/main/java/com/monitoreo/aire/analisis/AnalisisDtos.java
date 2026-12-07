package com.monitoreo.aire.analisis;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import com.monitoreo.aire.umbrales.UmbralDtos.Clasificacion;

public class AnalisisDtos {
    public record Punto(long id, int estacionId, String estacion, String contaminante, double latitud, double longitud,
                        double valor, String unidad, Instant fechaHora, Clasificacion clasificacion) {}
    public record Resultado(long cantidad, Double minimo, Double maximo, BigDecimal promedio, List<Punto> mediciones) {}
}
