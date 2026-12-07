package com.monitoreo.aire.zonas;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ZonaEstudioController.class)
@Import({SecurityConfig.class, ApiExceptionHandler.class})
@TestPropertySource(properties = "security.jwt.secret=dGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0LXRlc3QtdGVzdA==")
class ZonaControllerTest {
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    @MockBean UsuarioRepository usuarios;
    @MockBean ZonaEstudioService zonas;
    Rol rol;
    String token;
    static final String REQUEST = """
            {"nombre":"Zona","geometria":{"type":"Polygon","coordinates":[[[0,0],[1,0],[1,1],[0,0]]]}}
            """;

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
    void permisosDeLecturaYEscritura() throws Exception {
        mvc.perform(get("/api/zonas")).andExpect(status().isUnauthorized());
        for (String nombre : new String[] {"ADMINISTRADOR", "TECNICO", "ANALISTA", "CONSULTA"}) {
            when(rol.getNombre()).thenReturn(nombre);
            mvc.perform(get("/api/zonas").header("Authorization", token)).andExpect(status().isOk());
            mvc.perform(get("/api/zonas/1/estaciones").header("Authorization", token)).andExpect(status().isOk());
            mvc.perform(get("/api/zonas/1/estaciones-dentro").header("Authorization", token)).andExpect(status().isOk());
            int write = nombre.equals("ADMINISTRADOR") || nombre.equals("TECNICO") ? 201 : 403;
            int edit = write == 201 ? 200 : 403;
            int remove = nombre.equals("ADMINISTRADOR") ? 200 : 403;
            mvc.perform(post("/api/zonas").header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                    .andExpect(status().is(write));
            mvc.perform(put("/api/zonas/1").header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content(REQUEST))
                    .andExpect(status().is(edit));
            mvc.perform(delete("/api/zonas/1").header("Authorization", token)).andExpect(status().is(remove));
        }
    }
}
