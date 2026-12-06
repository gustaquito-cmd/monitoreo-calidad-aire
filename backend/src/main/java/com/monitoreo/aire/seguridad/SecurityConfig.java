package com.monitoreo.aire.seguridad;

import java.util.Base64;
import java.util.List;
import java.util.Set;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.monitoreo.aire.seguridad.AuthDtos.ErrorResponse;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    private static final Set<String> ROLES = Set.of("ADMIN", "TECNICO", "ANALISTA", "CONSULTA");

    @Bean
    SecretKey jwtKey(@Value("${security.jwt.secret}") String secret) {
        byte[] key = Base64.getDecoder().decode(secret);
        if (key.length < 32) {
            throw new IllegalArgumentException("JWT_SECRET debe contener al menos 32 bytes en base64");
        }
        return new SecretKeySpec(key, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey key) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> requiredClaims = jwt ->
                jwt.getExpiresAt() != null && jwt.getIssuedAt() != null && jwt.getSubject() != null
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer("monitoreo-aire"), requiredClaims));
        return decoder;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, UsuarioRepository usuarios, ObjectMapper json) throws Exception {
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/health", "/api/auth/login", "/api/auth/register").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> writeError(res, json, HttpStatus.UNAUTHORIZED))
                        .accessDeniedHandler((req, res, ex) -> writeError(res, json, HttpStatus.FORBIDDEN)))
                .oauth2ResourceServer(o -> o
                        .authenticationEntryPoint((req, res, ex) -> writeError(res, json, HttpStatus.UNAUTHORIZED))
                        .jwt(j -> j.jwtAuthenticationConverter(jwt -> {
                            int id;
                            try {
                                id = Integer.parseInt(jwt.getSubject());
                            } catch (NumberFormatException ex) {
                                throw new InvalidBearerTokenException("Token inválido");
                            }
                            Usuario usuario = usuarios.findById(id).filter(Usuario::isActivo)
                                    .orElseThrow(() -> new InvalidBearerTokenException("Token inválido"));
                            String role = usuario.getRol().getNombre();
                            if (role.equals("ADMINISTRADOR")) {
                                role = "ADMIN";
                            }
                            if (!ROLES.contains(role)) {
                                throw new InvalidBearerTokenException("Token inválido");
                            }
                            return new JwtAuthenticationToken(jwt,
                                    List.of(new SimpleGrantedAuthority("ROLE_" + role)), Integer.toString(id));
                        })))
                .build();
    }

    private static void writeError(jakarta.servlet.http.HttpServletResponse response, ObjectMapper json,
                                   HttpStatus status) throws java.io.IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), new ErrorResponse(status.value(), status == HttpStatus.UNAUTHORIZED
                ? "No autenticado" : "Acceso denegado"));
    }
}
