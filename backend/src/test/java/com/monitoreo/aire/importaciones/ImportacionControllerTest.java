package com.monitoreo.aire.importaciones;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ImportacionController.class)
@Import({SecurityConfig.class, ApiExceptionHandler.class})
@TestPropertySource(properties = "security.jwt.secret=dGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0LXRlc3QtdGVzdA==")
class ImportacionControllerTest {
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder encoder;
    @MockBean UsuarioRepository usuarios;
    @MockBean ImportacionService service;
    @MockBean ImportacionGeojsonService geojson;
    Rol rol;
    String token;

    @BeforeEach
    void setup() throws Exception {
        Usuario usuario = mock(Usuario.class);
        rol = mock(Rol.class);
        when(usuario.isActivo()).thenReturn(true);
        when(usuario.getRol()).thenReturn(rol);
        when(usuarios.findById(1)).thenReturn(Optional.of(usuario));
        Instant ahora = Instant.now();
        token = "Bearer " + encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("monitoreo-aire").subject("1")
                        .issuedAt(ahora).expiresAt(ahora.plusSeconds(600)).build())).getTokenValue();
        var resultado = new ImportacionDtos.Resultado(1, 1, 0, List.of());
        when(service.estaciones(any())).thenReturn(resultado);
        when(service.mediciones(any(), eq(1))).thenReturn(resultado);
        when(service.estacionesExcel(any())).thenReturn(resultado);
        when(service.medicionesExcel(any(), eq(1))).thenReturn(resultado);
        when(geojson.importar(any())).thenReturn(resultado);
    }

    @Test
    void exigeAutenticacionYRolesPermitidosEnAmbosEndpoints() throws Exception {
        for (String tipo : new String[] {"estaciones/csv", "mediciones/csv", "estaciones/excel",
                "mediciones/excel", "zonas/geojson"}) {
            String ruta = "/api/importaciones/" + tipo;
            MockMultipartFile archivo = new MockMultipartFile("archivo", "prueba.csv", "text/csv", "datos".getBytes());
            mvc.perform(multipart(ruta).file(archivo)).andExpect(status().isUnauthorized());
            for (String nombre : new String[] {"ADMINISTRADOR", "TECNICO"}) {
                when(rol.getNombre()).thenReturn(nombre);
                mvc.perform(multipart(ruta).file(archivo).header("Authorization", token))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.totalFilas").value(1));
            }
            for (String nombre : new String[] {"ANALISTA", "CONSULTA"}) {
                when(rol.getNombre()).thenReturn(nombre);
                mvc.perform(multipart(ruta).file(archivo).header("Authorization", token)).andExpect(status().isForbidden());
            }
        }
    }
}
