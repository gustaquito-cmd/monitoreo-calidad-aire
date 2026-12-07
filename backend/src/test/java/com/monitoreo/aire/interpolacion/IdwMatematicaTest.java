package com.monitoreo.aire.interpolacion;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.List;
import com.monitoreo.aire.interpolacion.IdwService.Punto;
import org.junit.jupiter.api.Test;

class IdwMatematicaTest {
    private final List<Punto> puntos = List.of(
            new Punto(0, 1, 10), new Punto(0, 2, 20), new Punto(1, 0, 40));

    @Test
    void calculaPesosInversosConDistanciasGeograficas() {
        // Distancias angulares desde (0,0): 1°, 2° y 1°; pesos para p=2: 1, 1/4, 1.
        double esperado = (10 + 20.0 / 4 + 40) / 2.25;
        assertThat(IdwService.estimar(0, 0, puntos, 2)).isCloseTo(esperado, org.assertj.core.data.Offset.offset(1e-10));
        double p1 = (10 + 20.0 / 2 + 40) / 2.5;
        assertThat(IdwService.estimar(0, 0, puntos, 1)).isCloseTo(p1, org.assertj.core.data.Offset.offset(1e-10));
    }

    @Test
    void devuelveElValorExactoEnLaEstacion() {
        assertThat(IdwService.estimar(0, 1, puntos, 2)).isEqualTo(10);
    }
}
