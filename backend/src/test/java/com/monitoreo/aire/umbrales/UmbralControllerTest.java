package com.monitoreo.aire.umbrales;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import com.monitoreo.aire.analisis.AnalisisController;
import com.monitoreo.aire.analisis.AnalisisDtos.Resultado;
import com.monitoreo.aire.analisis.AnalisisService;
import com.monitoreo.aire.seguridad.ApiExceptionHandler;
import com.monitoreo.aire.seguridad.Rol;
import com.monitoreo.aire.seguridad.SecurityConfig;
import com.monitoreo.aire.seguridad.Usuario;
import com.monitoreo.aire.seguridad.UsuarioRepository;
import com.monitoreo.aire.umbrales.UmbralDtos.Request;
import com.monitoreo.aire.umbrales.UmbralDtos.Response;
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

@WebMvcTest({UmbralController.class, AnalisisController.class})
@Import({SecurityConfig.class, ApiExceptionHandler.class})
@TestPropertySource(properties = "security.jwt.secret=dGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0LXRlc3QtdGVzdA==")
class UmbralControllerTest {
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    @MockBean UsuarioRepository usuarios;
    @MockBean UmbralService umbrales;
    @MockBean AnalisisService analisis;
    Rol rol;
    String token;
    static final String REQUEST = """
            {"contaminanteId":1,"nivel":"Configurado","valorDesde":0,"valorHasta":10,"colorHex":"#123456"}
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
    void consultaYPermisos() throws Exception {
        mvc.perform(get("/api/umbrales")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/analisis/mediciones").param("contaminanteId", "1")).andExpect(status().isUnauthorized());
        when(umbrales.listar(1)).thenReturn(List.of(new Response(2, 1, "Configurado", 0, 10.0, "#123456")));
        when(analisis.consultar(eq(1), any(), any())).thenReturn(new Resultado(0, null, null, null, List.of()));
        for (String nombre : List.of("ADMINISTRADOR", "TECNICO", "ANALISTA", "CONSULTA")) {
            when(rol.getNombre()).thenReturn(nombre);
            mvc.perform(get("/api/umbrales").param("contaminanteId", "1").header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].nivel").value("Configurado"));
        }
        when(rol.getNombre()).thenReturn("CONSULTA");
        mvc.perform(get("/api/analisis/mediciones").param("contaminanteId", "1")
                .param("desde", "2025-01-01T00:00:00Z").param("hasta", "2025-01-02T00:00:00Z")
                .header("Authorization", token)).andExpect(status().isOk()).andExpect(jsonPath("$.cantidad").value(0));
        for (String nombre : List.of("TECNICO", "ANALISTA", "CONSULTA")) {
            when(rol.getNombre()).thenReturn(nombre);
            mvc.perform(post("/api/umbrales").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                    .content(REQUEST)).andExpect(status().isForbidden());
            mvc.perform(put("/api/umbrales/2").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                    .content(REQUEST)).andExpect(status().isForbidden());
            mvc.perform(delete("/api/umbrales/2").header("Authorization", token)).andExpect(status().isForbidden());
        }
    }

    @Test
    void adminPuedeCrearEditarYEliminar() throws Exception {
        when(rol.getNombre()).thenReturn("ADMINISTRADOR");
        Response respuesta = new Response(2, 1, "Configurado", 0, 10.0, "#123456");
        when(umbrales.crear(any(Request.class))).thenReturn(respuesta);
        when(umbrales.editar(eq(2), any(Request.class))).thenReturn(respuesta);
        when(umbrales.eliminar(2)).thenReturn(respuesta);
        mvc.perform(post("/api/umbrales").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST)).andExpect(status().isCreated());
        mvc.perform(put("/api/umbrales/2").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST)).andExpect(status().isOk());
        mvc.perform(delete("/api/umbrales/2").header("Authorization", token)).andExpect(status().isOk());
        mvc.perform(post("/api/umbrales").header("Authorization", token).contentType(MediaType.APPLICATION_JSON)
                .content(REQUEST.replace("#123456", "red"))).andExpect(status().isBadRequest());
    }
}
