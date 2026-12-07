package com.monitoreo.aire.mapa;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import com.monitoreo.aire.mapa.MapaDtos.Estacion;
import com.monitoreo.aire.mapa.MapaDtos.Medicion;
import com.monitoreo.aire.mapa.MapaDtos.Meteorologia;
import com.monitoreo.aire.seguridad.ApiExceptionHandler;
import com.monitoreo.aire.seguridad.Rol;
import com.monitoreo.aire.seguridad.SecurityConfig;
import com.monitoreo.aire.seguridad.Usuario;
import com.monitoreo.aire.seguridad.UsuarioRepository;
import com.monitoreo.aire.umbrales.UmbralService;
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

@WebMvcTest(MapaController.class)
@Import({SecurityConfig.class, ApiExceptionHandler.class})
@TestPropertySource(properties = "security.jwt.secret=dGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0LXRlc3QtdGVzdA==")
class MapaControllerTest {
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    @MockBean UsuarioRepository usuarios;
    @MockBean MapaRepository mapa;
    @MockBean UmbralService umbrales;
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
    void requiereTokenYTodosLosRolesPuedenConsultar() throws Exception {
        mvc.perform(get("/api/mapa/estaciones")).andExpect(status().isUnauthorized());
        when(mapa.listar()).thenReturn(List.of());
        for (String nombre : List.of("ADMINISTRADOR", "TECNICO", "ANALISTA", "CONSULTA")) {
            when(rol.getNombre()).thenReturn(nombre);
            mvc.perform(get("/api/mapa/estaciones").header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        }
    }

    @Test
    void resumenIncluyeDatosOpcionalesSinInformacionSensible() throws Exception {
        when(rol.getNombre()).thenReturn("CONSULTA");
        Instant fecha = Instant.parse("2025-01-02T03:04:05Z");
        when(mapa.listar()).thenReturn(List.of(
                new Estacion(1, "Con datos", "A", 19, -99, 100.0, true,
                        new Medicion(1, "PM10", 22, "ug/m3", fecha, null), new Meteorologia(20.0, 3.0, 90.0, fecha)),
                new Estacion(2, "Sin datos", "B", 20, -100, null, false, null, null)));
        mvc.perform(get("/api/mapa/estaciones").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ultimaMedicion.contaminante").value("PM10"))
                .andExpect(jsonPath("$[0].ultimaMeteorologia.temperatura").value(20.0))
                .andExpect(jsonPath("$[0].ultimaMedicion.fechaHora").value("2025-01-02T03:04:05Z"))
                .andExpect(jsonPath("$[1].activa").value(false))
                .andExpect(jsonPath("$[1].ultimaMedicion").isEmpty())
                .andExpect(jsonPath("$[1].ultimaMeteorologia").isEmpty())
                .andExpect(jsonPath("$[0].registradoPor").doesNotExist())
                .andExpect(jsonPath("$[0].password").doesNotExist());
    }
}
