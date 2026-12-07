package com.monitoreo.aire.mediciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import com.monitoreo.aire.estaciones.Estacion;
import com.monitoreo.aire.estaciones.EstacionRepository;
import com.monitoreo.aire.seguridad.ApiExceptionHandler;
import com.monitoreo.aire.seguridad.Rol;
import com.monitoreo.aire.seguridad.SecurityConfig;
import com.monitoreo.aire.seguridad.Usuario;
import com.monitoreo.aire.seguridad.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(MedicionController.class)
@Import({SecurityConfig.class, ApiExceptionHandler.class, MedicionService.class})
@TestPropertySource(properties = "security.jwt.secret=dGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0LXRlc3QtdGVzdA==")
class MedicionControllerTest {
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    @MockBean UsuarioRepository usuarios;
    @MockBean EstacionRepository estaciones;
    @MockBean ContaminanteRepository contaminantes;
    @MockBean MedicionRepository mediciones;
    Rol rol;
    Usuario usuario;
    Estacion estacion;
    Contaminante contaminante;
    Medicion medicion;
    String token;
    static final String VALIDA = """
            {"estacionId":2,"contaminanteId":3,"valor":12.5,"fechaHora":"2025-01-02T03:04:05Z"}
            """;

    @BeforeEach
    void setup() {
        rol = mock(Rol.class);
        usuario = mock(Usuario.class);
        estacion = mock(Estacion.class);
        contaminante = mock(Contaminante.class);
        when(usuario.isActivo()).thenReturn(true);
        when(usuario.getId()).thenReturn(1);
        when(usuario.getNombre()).thenReturn("Registrador");
        when(usuario.getRol()).thenReturn(rol);
        when(usuarios.findById(1)).thenReturn(Optional.of(usuario));
        when(estacion.getId()).thenReturn(2);
        when(estacion.getNombre()).thenReturn("Estación");
        when(estacion.isActiva()).thenReturn(true);
        when(estaciones.findById(2)).thenReturn(Optional.of(estacion));
        when(contaminante.getId()).thenReturn(3);
        when(contaminante.getCodigo()).thenReturn("PM2_5");
        when(contaminante.getNombre()).thenReturn("PM2.5");
        when(contaminante.getUnidad()).thenReturn("ug/m3");
        when(contaminantes.findById(3)).thenReturn(Optional.of(contaminante));
        when(contaminantes.findAll(any(Sort.class))).thenReturn(List.of(contaminante));
        medicion = new Medicion();
        medicion.actualizar(estacion, contaminante, 12.5, LocalDateTime.parse("2025-01-02T03:04:05"));
        medicion.setRegistradoPor(usuario);
        when(mediciones.findById(7L)).thenReturn(Optional.of(medicion));
        when(mediciones.saveAndFlush(any(Medicion.class))).thenAnswer(i -> i.getArgument(0));
        when(mediciones.findAll(org.mockito.ArgumentMatchers.<Specification<Medicion>>any(), any(Sort.class)))
                .thenReturn(List.of(medicion));
        Instant ahora = Instant.now();
        token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("monitoreo-aire").subject("1")
                        .issuedAt(ahora).expiresAt(ahora.plusSeconds(600)).build())).getTokenValue();
    }

    String bearer() { return "Bearer " + token; }

    @Test
    void lecturaYFiltrosRequierenAutenticacion() throws Exception {
        when(rol.getNombre()).thenReturn("CONSULTA");
        mvc.perform(get("/api/mediciones")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/contaminantes").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].codigo").value("PM2_5"));
        mvc.perform(get("/api/mediciones").header("Authorization", bearer())
                .param("estacionId", "2").param("contaminanteId", "3")
                .param("desde", "2025-01-01T00:00:00Z").param("hasta", "2025-01-03T00:00:00Z"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].unidad").value("ug/m3"));
        mvc.perform(get("/api/mediciones/7").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.registradorId").value(1));
        mvc.perform(get("/api/mediciones").header("Authorization", bearer()).param("desde", "fecha"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/mediciones").header("Authorization", bearer()).param("estacionId", "no-numero"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/mediciones").header("Authorization", bearer())
                .param("desde", "2025-02-01T00:00:00Z").param("hasta", "2025-01-01T00:00:00Z"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void tecnicoCreaConRegistradorDelJwtYEditaSinCambiarlo() throws Exception {
        when(rol.getNombre()).thenReturn("TECNICO");
        mvc.perform(post("/api/mediciones").header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(VALIDA)).andExpect(status().isCreated()).andExpect(jsonPath("$.registradorId").value(1))
                .andExpect(jsonPath("$.fechaHora").value("2025-01-02T03:04:05Z"));
        ArgumentCaptor<Medicion> captor = ArgumentCaptor.forClass(Medicion.class);
        verify(mediciones).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getRegistradoPor()).isSameAs(usuario);
        mvc.perform(put("/api/mediciones/7").header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(VALIDA)).andExpect(status().isOk()).andExpect(jsonPath("$.registradorId").value(1));
        mvc.perform(post("/api/mediciones").header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(VALIDA.replace("\"valor\":12.5", "\"valor\":12.5,\"registradorId\":999")))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/mediciones/7").header("Authorization", bearer())).andExpect(status().isForbidden());
    }

    @Test
    void validaEntidadesEstadoValorYFecha() throws Exception {
        when(rol.getNombre()).thenReturn("TECNICO");
        mvc.perform(post("/api/mediciones").header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(VALIDA.replace("2025-01-02T03:04:05Z", Instant.now().plusSeconds(240).toString())))
                .andExpect(status().isCreated());
        for (String datos : new String[] {VALIDA.replace("\"valor\":12.5", "\"valor\":\"NaN\""),
                VALIDA.replace("\"valor\":12.5", "\"valor\":\"Infinity\""),
                VALIDA.replace("\"valor\":12.5", "\"valor\":null"),
                VALIDA.replace("2025-01-02T03:04:05Z", "fecha-invalida"),
                VALIDA.replace("2025-01-02T03:04:05Z", Instant.now().plusSeconds(360).toString())}) {
            mvc.perform(post("/api/mediciones").header("Authorization", bearer())
                    .contentType(MediaType.APPLICATION_JSON).content(datos)).andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/mediciones").header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(VALIDA.replace("\"estacionId\":2", "\"estacionId\":999"))).andExpect(status().isNotFound());
        mvc.perform(post("/api/mediciones").header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(VALIDA.replace("\"contaminanteId\":3", "\"contaminanteId\":999"))).andExpect(status().isNotFound());
        when(estacion.isActiva()).thenReturn(false);
        mvc.perform(post("/api/mediciones").header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(VALIDA)).andExpect(status().isBadRequest());
    }

    @Test
    void rolesRestringenEscrituraYAdminElimina() throws Exception {
        when(rol.getNombre()).thenReturn("CONSULTA");
        mvc.perform(post("/api/mediciones").header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(VALIDA)).andExpect(status().isForbidden());
        when(rol.getNombre()).thenReturn("ANALISTA");
        mvc.perform(put("/api/mediciones/7").header("Authorization", bearer()).contentType(MediaType.APPLICATION_JSON)
                .content(VALIDA)).andExpect(status().isForbidden());
        when(rol.getNombre()).thenReturn("ADMINISTRADOR");
        mvc.perform(delete("/api/mediciones/7").header("Authorization", bearer())).andExpect(status().isOk());
        verify(mediciones).delete(medicion);
        mvc.perform(get("/api/mediciones/999").header("Authorization", bearer())).andExpect(status().isNotFound());
    }
}
