package com.monitoreo.aire.reportes;

import java.nio.charset.StandardCharsets;
import com.monitoreo.aire.reportes.ReporteDtos.Reporte;
import com.monitoreo.aire.tiempo.FechasUtc;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reportes")
@PreAuthorize("hasAnyRole('ADMIN','TECNICO','ANALISTA','CONSULTA')")
public class ReporteController {
    private final ReporteService reportes;
    public ReporteController(ReporteService reportes) { this.reportes = reportes; }

    @GetMapping("/calidad-aire")
    public Reporte consultar(@RequestParam int contaminanteId, @RequestParam(required = false) Integer estacionId,
                             @RequestParam String desde, @RequestParam String hasta,
                             @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return reportes.consultar(contaminanteId, estacionId, FechasUtc.parse(desde), FechasUtc.parse(hasta), page, size);
    }

    @GetMapping("/calidad-aire.csv")
    public ResponseEntity<byte[]> csv(@RequestParam int contaminanteId, @RequestParam(required = false) Integer estacionId,
                                      @RequestParam String desde, @RequestParam String hasta) {
        var csv = reportes.csv(contaminanteId, estacionId, FechasUtc.parse(desde), FechasUtc.parse(hasta));
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(csv.nombreArchivo()).build().toString())
                .body(csv.contenido().getBytes(StandardCharsets.UTF_8));
    }
}
