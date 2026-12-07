package com.monitoreo.aire.analisis;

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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

@WebMvcTest(CorrelacionController.class)
@Import({SecurityConfig.class, ApiExceptionHandler.class})
@TestPropertySource(properties = "security.jwt.secret=dGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0LXRlc3QtdGVzdA==")
class CorrelacionControllerTest {
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    @MockBean UsuarioRepository usuarios;
    @MockBean CorrelacionService service;

    @Test
    void requiereAutenticacionYAdmiteTodosLosRoles() throws Exception {
        Usuario usuario = mock(Usuario.class);
        Rol rol = mock(Rol.class);
        when(usuario.isActivo()).thenReturn(true);
        when(usuario.getRol()).thenReturn(rol);
        when(usuarios.findById(1)).thenReturn(Optional.of(usuario));
        Instant ahora = Instant.now();
        String token = "Bearer " + encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("monitoreo-aire").subject("1").issuedAt(ahora).expiresAt(ahora.plusSeconds(600)).build())).getTokenValue();
        String url = "/api/analisis/correlacion?contaminanteId=1&variable=TEMPERATURA&desde=2025-01-01T00:00:00Z&hasta=2025-01-02T00:00:00Z";
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        for (String nombre : new String[] {"ADMINISTRADOR", "TECNICO", "ANALISTA", "CONSULTA"}) {
            when(rol.getNombre()).thenReturn(nombre);
            mvc.perform(get(url).header("Authorization", token)).andExpect(status().isOk());
        }
        mvc.perform(get("/api/analisis/correlacion").header("Authorization", token)).andExpect(status().isBadRequest());
        mvc.perform(get(url.replace("2025-01-01T00:00:00Z", "invalida")).header("Authorization", token)).andExpect(status().isBadRequest());
        when(service.analizar(anyInt(), isNull(), anyString(), any(), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Se requieren al menos 3 pares temporales válidos."));
        mvc.perform(get(url).header("Authorization", token)).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error").value("Se requieren al menos 3 pares temporales válidos."));
    }
}
