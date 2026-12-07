package com.monitoreo.aire.mediciones;

import java.time.Instant;
import java.time.ZoneOffset;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public class MedicionDtos {
    public record ContaminanteResponse(Integer id, String codigo, String nombre, String unidad) {
        static ContaminanteResponse from(Contaminante c) {
            return new ContaminanteResponse(c.getId(), c.getCodigo(), c.getNombre(), c.getUnidad());
        }
    }

    public record Request(@NotNull @Positive Integer estacionId, @NotNull @Positive Integer contaminanteId,
                          @NotNull Double valor, @NotNull Instant fechaHora) {}

    public record Response(Long id, Integer estacionId, String estacionNombre, Integer contaminanteId,
                           String contaminanteCodigo, String contaminanteNombre, String unidad, double valor,
                           Instant fechaHora, Integer registradorId, String registradorNombre) {
        static Response from(Medicion m) {
            var usuario = m.getRegistradoPor();
            return new Response(m.getId(), m.getEstacion().getId(), m.getEstacion().getNombre(),
                    m.getContaminante().getId(), m.getContaminante().getCodigo(), m.getContaminante().getNombre(),
                    m.getContaminante().getUnidad(), m.getValor(), m.getFechaHora().toInstant(ZoneOffset.UTC),
                    usuario == null ? null : usuario.getId(), usuario == null ? null : usuario.getNombre());
        }
    }
}
