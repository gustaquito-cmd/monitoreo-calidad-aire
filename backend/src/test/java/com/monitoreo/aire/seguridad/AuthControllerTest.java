package com.monitoreo.aire.seguridad;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;
import java.time.Instant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, AuthService.class, ApiExceptionHandler.class, AuthControllerTest.AdminEndpoint.class})
@TestPropertySource(properties = "security.jwt.secret=dGVzdC10ZXN0LXRlc3QtdGVzdC10ZXN0LXRlc3QtdGVzdA==")
class AuthControllerTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired PasswordEncoder passwords;
    @Autowired JwtEncoder encoder;
    @MockBean UsuarioRepository usuarios;
    @MockBean RolRepository roles;

    Usuario usuario;
    Rol consulta;

    @RestController
    static class AdminEndpoint {
        @GetMapping("/api/test-admin")
        @PreAuthorize("hasRole('ADMIN')")
        String admin() { return "ok"; }
    }

    @BeforeEach
    void setup() {
        consulta = mock(Rol.class);
        when(consulta.getNombre()).thenReturn("CONSULTA");
        usuario = mock(Usuario.class);
        when(usuario.getId()).thenReturn(1);
        when(usuario.getNombre()).thenReturn("Usuario");
        when(usuario.getEmail()).thenReturn("usuario@example.test");
        when(usuario.getPassword()).thenReturn(passwords.encode("clave-segura"));
        when(usuario.getRol()).thenReturn(consulta);
        when(usuario.isActivo()).thenReturn(true);
        when(usuarios.findByEmailIgnoreCase("usuario@example.test")).thenReturn(Optional.of(usuario));
        when(usuarios.findById(1)).thenReturn(Optional.of(usuario));
        when(roles.findByNombre("CONSULTA")).thenReturn(Optional.of(consulta));
    }

    private String login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new AuthDtos.LoginRequest(email, password))))
                .andReturn().getResponse().getContentAsString();
    }

    private String token() throws Exception {
        JsonNode response = json.readTree(login("usuario@example.test", "clave-segura"));
        return response.get("token").asText();
    }

    @Test
    void loginValidoYMeNoExponenPassword() throws Exception {
        String body = login("usuario@example.test", "clave-segura");
        JsonNode response = json.readTree(body);
        org.assertj.core.api.Assertions.assertThat(response.has("token")).isTrue();
        org.assertj.core.api.Assertions.assertThat(body).doesNotContain("password", "clave-segura", usuario.getPassword());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + response.get("token").asText()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("CONSULTA"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void credencialesIncorrectasEInexistentes() throws Exception {
        for (String email : new String[] {"usuario@example.test", "ausente@example.test"}) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(new AuthDtos.LoginRequest(email, "incorrecta"))))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void tokenAusenteInvalidoYUsuarioDesactivado() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer invalido"))
                .andExpect(status().isUnauthorized());
        String valid = token();
        when(usuario.isActivo()).thenReturn(false);
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + valid))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registroAsignadoConsultaYDuplicado() throws Exception {
        when(usuarios.saveAndFlush(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"nombre":"Nuevo","email":"nuevo@example.test","password":"clave-segura"}
                    """)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.rol").value("CONSULTA"))
                .andExpect(jsonPath("$.password").doesNotExist());
        when(usuarios.existsByEmailIgnoreCase(anyString())).thenReturn(true);
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"nombre":"Nuevo","email":"nuevo@example.test","password":"clave-segura"}
                    """)).andExpect(status().isConflict());
    }

    @Test
    void registroNoPermiteSeleccionarAdmin() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"nombre":"Nuevo","email":"nuevo@example.test","password":"clave-segura","rol":"ADMIN"}
                    """)).andExpect(status().isBadRequest());
    }

    @Test
    void autorizacionUsaRolActualYPermiteAdministrador() throws Exception {
        String valid = token();
        mvc.perform(get("/api/test-admin").header("Authorization", "Bearer " + valid))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("Acceso denegado"));
        when(consulta.getNombre()).thenReturn("ADMINISTRADOR");
        mvc.perform(get("/api/test-admin").header("Authorization", "Bearer " + valid))
                .andExpect(status().isOk());
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + valid))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("ADMIN"));
    }

    @Test
    void tokenExpiradoRechazado() throws Exception {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("monitoreo-aire").subject("1")
                .issuedAt(now.minusSeconds(600)).expiresAt(now.minusSeconds(300)).build();
        String expired = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        mvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }
}
