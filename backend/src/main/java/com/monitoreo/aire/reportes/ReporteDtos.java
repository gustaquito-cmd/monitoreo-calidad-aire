package com.monitoreo.aire.reportes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import com.monitoreo.aire.analisis.TemporalDtos.Punto;

public final class ReporteDtos {
    private ReporteDtos() {}

    public record Metadata(int contaminanteId, String codigo, String nombre, String unidad,
                           Integer estacionId, String estacionCodigo, String estacionNombre,
                           Instant desde, Instant hasta, Instant generadoEn,
                           long cantidadMediciones, int cantidadEstaciones) {}
    public record Resumen(long cantidad, Double minimo, Double maximo, BigDecimal promedio,
                          Instant primeraMedicion, Instant ultimaMedicion, String clasificacion, String colorHex) {}
    public record Estacion(int estacionId, String codigo, String nombre, long cantidad,
                           Double minimo, Double maximo, BigDecimal promedio, String clasificacion, String colorHex) {}
    public record Detalle(long medicionId, int estacionId, String estacionCodigo, String estacionNombre,
                          Instant fechaHora, double valor, String unidad, String clasificacion, String colorHex) {}
    public record Pagina(int page, int size, long totalElements, long totalPages, List<Detalle> mediciones) {}
    public record Reporte(Metadata metadata, Resumen resumen, List<Estacion> porEstacion,
                          String agrupacionUtilizada, List<Punto> serie, Pagina detalle) {}
}
