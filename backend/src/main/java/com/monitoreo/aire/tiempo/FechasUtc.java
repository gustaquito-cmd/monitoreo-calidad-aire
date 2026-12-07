package com.monitoreo.aire.tiempo;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class FechasUtc {
    private FechasUtc() {}

    public static Instant parse(String valor) {
        if (valor == null) return null;
        try {
            return Instant.parse(valor);
        } catch (DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
    }

    public static LocalDateTime local(Instant fecha) {
        return LocalDateTime.ofInstant(fecha, ZoneOffset.UTC);
    }

    public static boolean fueraDeTolerancia(Instant fecha) {
        return fecha.isAfter(Instant.now().plusSeconds(300));
    }
}
