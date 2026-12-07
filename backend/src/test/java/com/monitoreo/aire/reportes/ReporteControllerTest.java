package com.monitoreo.aire.reportes;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.time.Instant;
import java.util.Optional;
import com.monitoreo.aire.seguridad.ApiExceptionHandler;
import com.monitoreo.aire.seguridad.Rol;
import com.monitoreo.aire.seguridad.SecurityConfig;
import com.monitoreo.aire.seguridad.Usuario;
import com.monitoreo.aire.seguridad.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ReporteController.class)
@Import({SecurityConfig.class, ApiExceptionHandler.class})
@TestPropertySource(properties = "security.jwt.secret=dGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0LXRlc3QtdGVzdA==")
class ReporteControllerTest {
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    @MockBean UsuarioRepository usuarios;
    @MockBean ReporteService reportes;
    Rol rol;
    String token;
    String query = "?contaminanteId=1&desde=2025-01-01T00:00:00Z&hasta=2025-02-01T00:00:00Z";

    @BeforeEach
    void setup() {
        Usuario usuario = mock(Usuario.class);
        rol = mock(Rol.class);
        when(usuario.isActivo()).thenReturn(true);
        when(usuario.getRol()).thenReturn(rol);
        when(usuarios.findById(1)).thenReturn(Optional.of(usuario));
        Instant ahora = Instant.now();
        token = "Bearer " + encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("monitoreo-aire").subject("1")
                        .issuedAt(ahora).expiresAt(ahora.plusSeconds(600)).build())).getTokenValue();
        when(reportes.csv(anyInt(), any(), any(), any())).thenReturn(new ReporteService.Csv("reporte_PM2_5.csv", "fecha_hora_utc\r\n\"Estación\"\r\n"));
    }

    @Test
    void autenticaPermiteRolesYEntregaCsvUtf8() throws Exception {
        mvc.perform(get("/api/reportes/calidad-aire" + query)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/reportes/calidad-aire.csv" + query)).andExpect(status().isUnauthorized());
        for (String nombre : new String[] {"ADMINISTRADOR", "TECNICO", "ANALISTA", "CONSULTA"}) {
            when(rol.getNombre()).thenReturn(nombre);
            mvc.perform(get("/api/reportes/calidad-aire" + query).header("Authorization", token)).andExpect(status().isOk());
            mvc.perform(get("/api/reportes/calidad-aire.csv" + query).header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                    .andExpect(header().string("Content-Disposition", "attachment; filename=\"reporte_PM2_5.csv\""))
                    .andExpect(content().bytes("fecha_hora_utc\r\n\"Estación\"\r\n".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        }
        when(reportes.csv(anyInt(), any(), any(), any())).thenThrow(new LimiteCsvException());
        mvc.perform(get("/api/reportes/calidad-aire.csv" + query).header("Authorization", token))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value(
                        "El reporte excede el límite máximo de exportación; reduzca el rango de fechas o seleccione una estación."));
        mvc.perform(get("/api/reportes/calidad-aire").header("Authorization", token)).andExpect(status().isBadRequest());
    }
}
