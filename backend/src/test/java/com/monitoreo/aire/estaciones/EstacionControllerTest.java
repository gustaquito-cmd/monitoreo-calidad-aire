package com.monitoreo.aire.estaciones;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(EstacionController.class)
@Import({SecurityConfig.class, ApiExceptionHandler.class, EstacionService.class})
@TestPropertySource(properties = "security.jwt.secret=dGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0LXRlc3QtdGVzdA==")
class EstacionControllerTest {
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    @MockBean UsuarioRepository usuarios;
    @MockBean EstacionRepository estaciones;
    @MockBean JdbcTemplate jdbc;
    Rol rol;
    String token;
    Estacion estacion;
    static final String VALIDA = """
            {"codigo":"E1","nombre":"Estación","latitud":19.43,"longitud":-99.13,"elevacion":2200}
            """;

    @BeforeEach
    void setup() {
        rol = mock(Rol.class);
        Usuario usuario = mock(Usuario.class);
        when(usuario.isActivo()).thenReturn(true);
        when(usuario.getRol()).thenReturn(rol);
        when(usuarios.findById(1)).thenReturn(Optional.of(usuario));
        Instant ahora = Instant.now();
        token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("monitoreo-aire").subject("1")
                        .issuedAt(ahora).expiresAt(ahora.plusSeconds(600)).build())).getTokenValue();
        estacion = new Estacion();
        estacion.actualizar("E1", "Estación", null,
                new org.locationtech.jts.geom.GeometryFactory(new org.locationtech.jts.geom.PrecisionModel(), 4326)
                        .createPoint(new org.locationtech.jts.geom.Coordinate(-99.13, 19.43)), 2200.0, null);
        when(estaciones.findById(1)).thenReturn(Optional.of(estacion));
        when(estaciones.findAll()).thenReturn(List.of(estacion));
        when(estaciones.saveAndFlush(any(Estacion.class))).thenAnswer(i -> i.getArgument(0));
    }

    String bearer() { return "Bearer " + token; }

    @Test
    void consultarYListarConTokenYRechazarSinToken() throws Exception {
        when(rol.getNombre()).thenReturn("CONSULTA");
        mvc.perform(get("/api/estaciones")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/estaciones").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].latitud").value(19.43))
                .andExpect(jsonPath("$[0].longitud").value(-99.13));
        mvc.perform(get("/api/estaciones/1").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.codigo").value("E1"));
        mvc.perform(get("/api/estaciones/999").header("Authorization", bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void tecnicoCreaEditaPeroNoCambiaEstado() throws Exception {
        when(rol.getNombre()).thenReturn("TECNICO");
        mvc.perform(post("/api/estaciones").header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON).content(VALIDA))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.activa").value(true));
        mvc.perform(put("/api/estaciones/1").header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON).content(VALIDA)).andExpect(status().isOk());
        mvc.perform(delete("/api/estaciones/1").header("Authorization", bearer())).andExpect(status().isForbidden());
        mvc.perform(patch("/api/estaciones/1/estado").header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"activa\":false}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/estaciones/1").header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON).content(VALIDA.replace("\"elevacion\":2200", "\"activa\":false")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void consultaYAnalistaNoEscriben() throws Exception {
        when(rol.getNombre()).thenReturn("CONSULTA");
        mvc.perform(post("/api/estaciones").header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON).content(VALIDA)).andExpect(status().isForbidden());
        when(rol.getNombre()).thenReturn("ANALISTA");
        mvc.perform(put("/api/estaciones/1").header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON).content(VALIDA)).andExpect(status().isForbidden());
        mvc.perform(get("/api/estaciones").header("Authorization", bearer())).andExpect(status().isOk());
    }

    @Test
    void administradorDesactivaYReactiva() throws Exception {
        when(rol.getNombre()).thenReturn("ADMINISTRADOR");
        mvc.perform(delete("/api/estaciones/1").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.activa").value(false));
        mvc.perform(patch("/api/estaciones/1/estado").header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON).content("{\"activa\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.activa").value(true));
    }

    @Test
    void validaCoordenadasDuplicadoYZona() throws Exception {
        when(rol.getNombre()).thenReturn("TECNICO");
        for (String datos : new String[] {VALIDA.replace("19.43", "91"), VALIDA.replace("-99.13", "-181"),
                VALIDA.replace("2200", "\"NaN\""), VALIDA.replace("19.43", "\"NaN\"")}) {
            mvc.perform(post("/api/estaciones").header("Authorization", bearer())
                    .contentType(MediaType.APPLICATION_JSON).content(datos)).andExpect(status().isBadRequest());
        }
        when(estaciones.existsByCodigo("E1")).thenReturn(true);
        mvc.perform(post("/api/estaciones").header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON).content(VALIDA)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("El código de estación ya existe"));
        when(estaciones.existsByCodigo("E1")).thenReturn(false);
        when(jdbc.queryForObject(any(String.class), org.mockito.ArgumentMatchers.eq(Boolean.class),
                org.mockito.ArgumentMatchers.eq(123))).thenReturn(false);
        mvc.perform(post("/api/estaciones").header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON).content(VALIDA.replace("\"elevacion\":2200", "\"zonaId\":123")))
                .andExpect(status().isNotFound());
    }
}
