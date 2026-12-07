package com.monitoreo.aire.analisis;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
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
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(TemporalController.class)
@Import({SecurityConfig.class, ApiExceptionHandler.class})
@TestPropertySource(properties = "security.jwt.secret=dGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0LXRlc3QtdGVzdA==")
class TemporalControllerTest {
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    @MockBean UsuarioRepository usuarios;
    @MockBean TemporalService service;
    Rol rol;
    String token;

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
    }

    @Test
    void autenticacionRolesYParametrosRequeridos() throws Exception {
        String serie = "/api/analisis/temporal?contaminanteId=1&desde=2025-01-01T00:00:00Z&hasta=2025-02-01T00:00:00Z&agrupacion=DIA";
        String comparacion = "/api/analisis/comparacion?contaminanteId=1&periodoADesde=2025-01-01T00:00:00Z&periodoAHasta=2025-01-02T00:00:00Z&periodoBDesde=2025-02-01T00:00:00Z&periodoBHasta=2025-02-02T00:00:00Z";
        mvc.perform(get(serie)).andExpect(status().isUnauthorized());
        mvc.perform(get(comparacion)).andExpect(status().isUnauthorized());
        for (String nombre : new String[] {"ADMINISTRADOR", "TECNICO", "ANALISTA", "CONSULTA"}) {
            when(rol.getNombre()).thenReturn(nombre);
            mvc.perform(get(serie).header("Authorization", token)).andExpect(status().isOk());
            mvc.perform(get(comparacion).header("Authorization", token)).andExpect(status().isOk());
        }
        mvc.perform(get("/api/analisis/temporal").header("Authorization", token)).andExpect(status().isBadRequest());
        mvc.perform(get(serie.replace("2025-01-01T00:00:00Z", "invalida")).header("Authorization", token)).andExpect(status().isBadRequest());
    }
}
