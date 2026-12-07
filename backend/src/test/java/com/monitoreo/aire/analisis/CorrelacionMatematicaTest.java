package com.monitoreo.aire.analisis;

import static org.assertj.core.api.Assertions.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import com.monitoreo.aire.analisis.CorrelacionDtos.Punto;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class CorrelacionMatematicaTest {
    private List<Punto> puntos(double[] x, double[] y) {
        List<Punto> puntos = new ArrayList<>();
        for (int i = 0; i < x.length; i++) puntos.add(new Punto(1, "Estación", Instant.EPOCH.plusSeconds(i * 3600L), x[i], y[i], null));
        return puntos;
    }

    @Test
    void calculaCorrelacionesYEstadisticasConocidas() {
        var positivo = CorrelacionMatematica.calcular(puntos(new double[] {1, 2, 3}, new double[] {2, 4, 6}));
        assertThat(positivo.r()).isCloseTo(1, within(1e-12));
        assertThat(positivo.direccion()).isEqualTo("POSITIVA");
        assertThat(positivo.intensidad()).isEqualTo("MUY_FUERTE");
        assertThat(positivo.mediaX()).isCloseTo(2, within(1e-12));
        assertThat(positivo.mediaY()).isCloseTo(4, within(1e-12));
        assertThat(positivo.desviacionX()).isCloseTo(1, within(1e-12));
        assertThat(positivo.desviacionY()).isCloseTo(2, within(1e-12));
        var negativo = CorrelacionMatematica.calcular(puntos(new double[] {1, 2, 3}, new double[] {6, 4, 2}));
        assertThat(negativo.r()).isCloseTo(-1, within(1e-12));
        assertThat(negativo.direccion()).isEqualTo("NEGATIVA");
        var nulo = CorrelacionMatematica.calcular(puntos(new double[] {-1, 0, 1}, new double[] {1, -2, 1}));
        assertThat(nulo.r()).isCloseTo(0, within(1e-12));
        assertThat(nulo.direccion()).isEqualTo("NULA");
        assertThat(nulo.intensidad()).isEqualTo("MUY_DEBIL");
        var conocido = CorrelacionMatematica.calcular(puntos(new double[] {1, 2, 3, 4}, new double[] {1, 2, 4, 3}));
        assertThat(conocido.r()).isCloseTo(0.8, within(1e-12));
        assertThat(conocido.intensidad()).isEqualTo("MUY_FUERTE");
        assertThat(Double.isFinite(conocido.r())).isTrue();
    }

    @Test
    void clasificaIntensidades() {
        double[] x = {-1, 0, 1}, z = {1 / Math.sqrt(3), -2 / Math.sqrt(3), 1 / Math.sqrt(3)};
        double[] rs = {0.1, 0.3, 0.5, 0.7, 0.9};
        String[] niveles = {"MUY_DEBIL", "DEBIL", "MODERADA", "FUERTE", "MUY_FUERTE"};
        for (int i = 0; i < rs.length; i++) {
            double r = rs[i], s = Math.sqrt(1 - r * r);
            var resultado = CorrelacionMatematica.calcular(puntos(x, new double[] {
                    r * x[0] + s * z[0], r * x[1] + s * z[1], r * x[2] + s * z[2]}));
            assertThat(resultado.r()).isCloseTo(r, within(1e-12));
            assertThat(resultado.intensidad()).isEqualTo(niveles[i]);
        }
    }

    @Test
    void rechazaPocosParesYSeriesConstantes() {
        for (var datos : List.of(puntos(new double[] {1, 2}, new double[] {1, 2}),
                puntos(new double[] {1, 1, 1}, new double[] {1, 2, 3}),
                puntos(new double[] {1, 2, 3}, new double[] {1, 1, 1}))) {
            assertThatThrownBy(() -> CorrelacionMatematica.calcular(datos))
                    .isInstanceOfSatisfying(ResponseStatusException.class,
                            e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY));
        }
    }
}
