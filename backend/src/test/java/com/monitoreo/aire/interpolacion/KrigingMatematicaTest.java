package com.monitoreo.aire.interpolacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.data.Offset.offset;
import java.util.Arrays;
import java.util.List;
import com.monitoreo.aire.interpolacion.IdwService.Punto;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class KrigingMatematicaTest {
    @Test
    void prediccionSimetricaYValoresExactosEnTodosLosModelos() {
        List<Punto> puntos = List.of(new Punto(0, -1, 10), new Punto(0, 1, 30), new Punto(1, 0, 20));
        for (var modelo : KrigingMatematica.Modelo.values()) {
            var calculo = new KrigingMatematica(puntos, modelo);
            var pred = calculo.estimar(0, 0);
            var v = calculo.variograma();
            double a = gamma(IdwService.distancia(0, -1, 0, 1), v, modelo);
            double b = gamma(IdwService.distancia(0, -1, 1, 0), v, modelo);
            double peso = b / (4 * b - a);
            assertThat(Arrays.stream(pred.pesos()).sum()).isCloseTo(1, offset(1e-10));
            assertThat(pred.pesos()[0]).isCloseTo(peso, offset(1e-9));
            assertThat(pred.pesos()[1]).isCloseTo(peso, offset(1e-9));
            assertThat(pred.pesos()[2]).isCloseTo(1 - 2 * peso, offset(1e-9));
            assertThat(pred.valor()).isCloseTo(20, offset(1e-8));
            assertThat(pred.varianza()).isFinite().isGreaterThanOrEqualTo(0);
            for (Punto p : puntos) {
                var exacto = calculo.estimar(p.latitud(), p.longitud());
                assertThat(exacto.valor()).isCloseTo(p.valor(), offset(1e-8));
                assertThat(exacto.varianza()).isCloseTo(0, offset(1e-8));
            }
        }
    }

    private double gamma(double distancia, KrigingMatematica.Variograma v, KrigingMatematica.Modelo modelo) {
        double h = distancia / v.range();
        double f = switch (modelo) {
            case ESFERICO -> h >= 1 ? 1 : 1.5 * h - 0.5 * h * h * h;
            case EXPONENCIAL -> 1 - Math.exp(-3 * h);
            case GAUSSIANO -> 1 - Math.exp(-3 * h * h);
        };
        return v.nugget() + (v.sill() - v.nugget()) * f;
    }

    @Test
    void datosConstantesProducenSuperficieConstante() {
        var k = new KrigingMatematica(List.of(new Punto(0, 0, 7), new Punto(0, 1, 7),
                new Punto(1, 0, 7)), KrigingMatematica.Modelo.ESFERICO);
        assertThat(k.estimar(.3, .3).valor()).isEqualTo(7);
        assertThat(k.estimar(.3, .3).varianza()).isZero();
    }

    @Test
    void rechazaPocosPuntosColinealesYCoordenadasProblematicas() {
        var modelo = KrigingMatematica.Modelo.ESFERICO;
        assertThatThrownBy(() -> new KrigingMatematica(List.of(new Punto(0, 0, 1), new Punto(0, 1, 2)), modelo))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> new KrigingMatematica(List.of(new Punto(0, 0, 1), new Punto(0, 1, 2),
                new Punto(0, 2, 3)), modelo)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> new KrigingMatematica(List.of(new Punto(0, 0, 1), new Punto(0, 0.000000001, 2),
                new Punto(1, 0, 3)), modelo)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> new KrigingMatematica(List.of(new Punto(0, 0, 10), new Punto(0, 90, 20),
                new Punto(90, 0, 30)), modelo)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> new KrigingMatematica(List.of(new Punto(0, 0, 10),
                new Punto(0, 0.000001, 10), new Punto(1, 0, 30)), KrigingMatematica.Modelo.GAUSSIANO))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getReason()).contains("sistema de Kriging"));
    }
}
