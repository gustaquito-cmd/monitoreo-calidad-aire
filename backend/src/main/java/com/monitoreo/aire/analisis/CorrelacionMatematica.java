package com.monitoreo.aire.analisis;

import java.util.List;
import com.monitoreo.aire.analisis.CorrelacionDtos.Punto;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class CorrelacionMatematica {
    private CorrelacionMatematica() {}

    record Estadisticas(double r, String direccion, String intensidad, double mediaX, double mediaY,
                        double desviacionX, double desviacionY) {}

    static Estadisticas calcular(List<Punto> puntos) {
        if (puntos.size() < 3) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "Se requieren al menos 3 pares temporales válidos.");
        double mediaX = 0, mediaY = 0, sumaX = 0, sumaY = 0, sumaXY = 0;
        int n = 0;
        for (Punto punto : puntos) {
            double x = punto.variable(), y = punto.concentracion();
            if (!Double.isFinite(x) || !Double.isFinite(y)) throw new IllegalStateException("Datos no finitos en correlación");
            n++;
            double dx = x - mediaX, dy = y - mediaY;
            mediaX += dx / n;
            mediaY += dy / n;
            sumaX += dx * (x - mediaX);
            sumaY += dy * (y - mediaY);
            sumaXY += dx * (y - mediaY);
        }
        if (sumaX == 0 || sumaY == 0) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                "La correlación no está definida porque una de las series no presenta variación.");
        double desviacionX = Math.sqrt(sumaX / (n - 1)), desviacionY = Math.sqrt(sumaY / (n - 1));
        double producto = sumaX * sumaY;
        double r = Double.isFinite(producto) && producto > 0
                ? sumaXY / Math.sqrt(producto) : (sumaXY / Math.sqrt(sumaX)) / Math.sqrt(sumaY);
        if (!Double.isFinite(r) || !Double.isFinite(desviacionX) || !Double.isFinite(desviacionY)
                || !Double.isFinite(mediaX) || !Double.isFinite(mediaY)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "No se pudo calcular la correlación con estos valores.");
        }
        r = Math.max(-1, Math.min(1, r));
        double magnitud = Math.abs(r);
        String intensidad = magnitud < 0.20 ? "MUY_DEBIL" : magnitud < 0.40 ? "DEBIL"
                : magnitud < 0.60 ? "MODERADA" : magnitud < 0.80 ? "FUERTE" : "MUY_FUERTE";
        String direccion = r > 0 ? "POSITIVA" : r < 0 ? "NEGATIVA" : "NULA";
        return new Estadisticas(r, direccion, intensidad, mediaX, mediaY, desviacionX, desviacionY);
    }
}
