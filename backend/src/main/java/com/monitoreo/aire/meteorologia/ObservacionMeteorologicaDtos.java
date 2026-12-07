package com.monitoreo.aire.meteorologia;

import java.time.Instant;
import java.time.ZoneOffset;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class ObservacionMeteorologicaDtos {
    public record Request(@NotNull @Positive Integer estacionId, Double temperatura, Double velocidadViento,
                          Double direccionViento, @NotNull Instant fechaHora) {}

    public record Response(Long id, Integer estacionId, String estacionNombre, Double temperatura,
                           Double velocidadViento, Double direccionViento, Instant fechaHora) {
        static Response from(ObservacionMeteorologica o) {
            return new Response(o.getId(), o.getEstacion().getId(), o.getEstacion().getNombre(),
                    o.getTemperatura(), o.getVelocidadViento(), o.getDireccionViento(),
                    o.getFechaHora().toInstant(ZoneOffset.UTC));
        }
    }
}
