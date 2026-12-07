package com.monitoreo.aire.interpolacion;

import java.util.ArrayList;
import java.util.List;
import com.monitoreo.aire.interpolacion.IdwService.Punto;
import org.apache.commons.math3.linear.Array2DRowRealMatrix;
import org.apache.commons.math3.linear.ArrayRealVector;
import org.apache.commons.math3.linear.DecompositionSolver;
import org.apache.commons.math3.linear.LUDecomposition;
import org.apache.commons.math3.linear.RealMatrix;
import org.apache.commons.math3.linear.SingularValueDecomposition;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class KrigingMatematica {
    enum Modelo { ESFERICO, EXPONENCIAL, GAUSSIANO }
    record Variograma(double nugget, double sill, double range) {}
    record Prediccion(double valor, double varianza, double[] pesos) {}
    private record Par(double distancia, double gamma) {}
    private record Bin(double distancia, double gamma, int cantidad) {}

    private final List<Punto> puntos;
    private final Modelo modelo;
    private final Variograma variograma;
    private final DecompositionSolver solver;
    private final boolean constante;

    KrigingMatematica(List<Punto> puntos, Modelo modelo) {
        this.puntos = List.copyOf(puntos);
        this.modelo = modelo;
        if (puntos.size() < 3 || modelo == null) throw error("Se requieren al menos tres ubicaciones.");
        for (Punto p : puntos) {
            if (!Double.isFinite(p.latitud()) || !Double.isFinite(p.longitud()) || !Double.isFinite(p.valor()))
                throw error("Los datos contienen valores no finitos.");
        }
        Coordinate[] coordenadas = puntos.stream().map(p -> new Coordinate(p.longitud(), p.latitud()))
                .toArray(Coordinate[]::new);
        if (new GeometryFactory().createMultiPointFromCoords(coordenadas).convexHull().getDimension() != 2)
            throw error("Se requieren al menos tres ubicaciones no colineales.");
        double minimo = puntos.stream().mapToDouble(Punto::valor).min().orElseThrow();
        double maximo = puntos.stream().mapToDouble(Punto::valor).max().orElseThrow();
        constante = maximo - minimo <= 1e-12 * Math.max(1, Math.max(Math.abs(minimo), Math.abs(maximo)));
        List<Par> pares = new ArrayList<>();
        for (int i = 0; i < puntos.size(); i++) {
            for (int j = 0; j < i; j++) {
                Punto a = puntos.get(i), b = puntos.get(j);
                double h = IdwService.distancia(a.latitud(), a.longitud(), b.latitud(), b.longitud());
                double diferencia = a.valor() - b.valor();
                double gamma = 0.5 * diferencia * diferencia;
                if (!Double.isFinite(h) || h < 0.01 || !Double.isFinite(gamma))
                    throw error("Las ubicaciones son demasiado cercanas o los datos no son estables.");
                pares.add(new Par(h, gamma));
            }
        }
        if (constante) {
            variograma = new Variograma(0, 0, 0);
            solver = null;
            return;
        }
        variograma = ajustar(pares, modelo);
        int n = puntos.size();
        double[][] matriz = new double[n + 1][n + 1];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < i; j++) {
                Punto a = puntos.get(i), b = puntos.get(j);
                matriz[i][j] = matriz[j][i] = semivarianza(
                        IdwService.distancia(a.latitud(), a.longitud(), b.latitud(), b.longitud()),
                        variograma, modelo) / variograma.sill();
            }
            matriz[i][n] = matriz[n][i] = 1;
        }
        RealMatrix sistema = new Array2DRowRealMatrix(matriz, false);
        SingularValueDecomposition svd = new SingularValueDecomposition(sistema);
        if (!Double.isFinite(svd.getConditionNumber()) || svd.getConditionNumber() > 1e10)
            throw error("El sistema de Kriging es singular o numéricamente inestable.");
        solver = new LUDecomposition(sistema, 1e-12).getSolver();
        if (!solver.isNonSingular()) throw error("El sistema de Kriging es singular.");
    }

    Variograma variograma() { return variograma; }

    Prediccion estimar(double latitud, double longitud) {
        int n = puntos.size();
        if (constante) return new Prediccion(puntos.get(0).valor(), 0, new double[0]);
        double[] rhs = new double[n + 1];
        for (int i = 0; i < n; i++) {
            Punto p = puntos.get(i);
            double distancia = IdwService.distancia(latitud, longitud, p.latitud(), p.longitud());
            rhs[i] = semivarianza(distancia, variograma, modelo) / variograma.sill();
        }
        rhs[n] = 1;
        double[] solucion = solver.solve(new ArrayRealVector(rhs, false)).toArray();
        double valor = 0, suma = 0, varianza = solucion[n];
        for (int i = 0; i < n; i++) {
            suma += solucion[i];
            valor += solucion[i] * puntos.get(i).valor();
            varianza += solucion[i] * rhs[i];
        }
        varianza *= variograma.sill();
        double tolerancia = 1e-9 * variograma.sill();
        if (!Double.isFinite(valor) || !Double.isFinite(varianza) || !Double.isFinite(suma)
                || Math.abs(suma - 1) > 1e-7 || varianza < -tolerancia)
            throw error("La predicción de Kriging es numéricamente inestable.");
        return new Prediccion(valor, Math.max(0, varianza), java.util.Arrays.copyOf(solucion, n));
    }

    private static Variograma ajustar(List<Par> pares, Modelo modelo) {
        pares.sort(java.util.Comparator.comparingDouble(Par::distancia));
        int cantidadBins = Math.min(pares.size(), Math.min(8, Math.max(3, (int) Math.sqrt(pares.size()))));
        List<Bin> bins = new ArrayList<>();
        for (int b = 0; b < cantidadBins; b++) {
            int inicio = b * pares.size() / cantidadBins, fin = (b + 1) * pares.size() / cantidadBins;
            double h = 0, gamma = 0;
            for (int i = inicio; i < fin; i++) { h += pares.get(i).distancia(); gamma += pares.get(i).gamma(); }
            bins.add(new Bin(h / (fin - inicio), gamma / (fin - inicio), fin - inicio));
        }
        double maxDistancia = pares.get(pares.size() - 1).distancia();
        double mejorError = Double.POSITIVE_INFINITY;
        Variograma mejor = null;
        for (int r = 0; r <= 80; r++) {
            double rango = maxDistancia * 0.25 * Math.pow(8, r / 80.0);
            double sw = 0, sf = 0, sff = 0, sy = 0, sfy = 0;
            for (Bin bin : bins) {
                double f = forma(bin.distancia() / rango, modelo), w = bin.cantidad();
                sw += w; sf += w * f; sff += w * f * f; sy += w * bin.gamma(); sfy += w * f * bin.gamma();
            }
            double denom = sw * sff - sf * sf;
            if (denom <= 1e-12 * sw * sff) continue;
            double nugget = (sy * sff - sf * sfy) / denom;
            double parcial = (sw * sfy - sf * sy) / denom;
            if (nugget < 0) { nugget = 0; parcial = sfy / sff; }
            if (parcial <= 0) continue;
            double error = 0;
            for (Bin bin : bins) {
                double diferencia = bin.gamma() - nugget - parcial * forma(bin.distancia() / rango, modelo);
                error += bin.cantidad() * diferencia * diferencia;
            }
            if (Double.isFinite(error) && error < mejorError && Double.isFinite(nugget + parcial)) {
                mejorError = error;
                mejor = new Variograma(nugget, nugget + parcial, rango);
            }
        }
        if (mejor == null || mejor.sill() <= 0 || !Double.isFinite(mejor.range()))
            throw error("No se pudo ajustar un variograma estable para los datos.");
        return mejor;
    }

    private static double semivarianza(double distancia, Variograma v, Modelo modelo) {
        if (distancia == 0) return 0;
        return v.nugget() + (v.sill() - v.nugget()) * forma(distancia / v.range(), modelo);
    }

    private static double forma(double h, Modelo modelo) {
        return switch (modelo) {
            case ESFERICO -> h >= 1 ? 1 : 1.5 * h - 0.5 * h * h * h;
            case EXPONENCIAL -> -Math.expm1(-3 * h);
            case GAUSSIANO -> -Math.expm1(-3 * h * h);
        };
    }

    private static ResponseStatusException error(String mensaje) {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, mensaje);
    }
}
