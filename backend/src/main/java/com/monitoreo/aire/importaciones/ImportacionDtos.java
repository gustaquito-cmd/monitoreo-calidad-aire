package com.monitoreo.aire.importaciones;

import java.util.List;

public final class ImportacionDtos {
    private ImportacionDtos() {}
    public record ErrorFila(long fila, String campo, String mensaje) {}
    public record Resultado(int totalFilas, int importadas, int rechazadas, List<ErrorFila> errores) {}
}
