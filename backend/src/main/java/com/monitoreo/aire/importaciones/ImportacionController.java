package com.monitoreo.aire.importaciones;

import java.io.IOException;
import com.monitoreo.aire.importaciones.ImportacionDtos.Resultado;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/importaciones")
@PreAuthorize("hasAnyRole('ADMIN','TECNICO')")
public class ImportacionController {
    private final ImportacionService service;
    private final ImportacionGeojsonService geojson;
    public ImportacionController(ImportacionService service, ImportacionGeojsonService geojson) {
        this.service = service;
        this.geojson = geojson;
    }

    @PostMapping(value = "/estaciones/csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Resultado estaciones(@RequestPart("archivo") MultipartFile archivo) throws IOException {
        return service.estaciones(archivo);
    }

    @PostMapping(value = "/mediciones/csv", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Resultado mediciones(@RequestPart("archivo") MultipartFile archivo, Authentication authentication) throws IOException {
        return service.mediciones(archivo, Integer.parseInt(authentication.getName()));
    }

    @PostMapping(value = "/estaciones/excel", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Resultado estacionesExcel(@RequestPart("archivo") MultipartFile archivo) throws IOException {
        return service.estacionesExcel(archivo);
    }

    @PostMapping(value = "/mediciones/excel", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Resultado medicionesExcel(@RequestPart("archivo") MultipartFile archivo, Authentication authentication) throws IOException {
        return service.medicionesExcel(archivo, Integer.parseInt(authentication.getName()));
    }

    @PostMapping(value = "/zonas/geojson", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Resultado zonas(@RequestPart("archivo") MultipartFile archivo) throws IOException {
        return geojson.importar(archivo);
    }
}
