package com.monitoreo.aire.importaciones;

import java.util.List;
import java.util.Map;
import com.monitoreo.aire.importaciones.ImportacionDtos.ErrorFila;

record ImportacionFila(long numero, Map<String, String> valores, List<ErrorFila> errores) {
    String get(String campo) { return valores.getOrDefault(campo, ""); }
    boolean isMapped(String campo) { return valores.containsKey(campo); }
}
