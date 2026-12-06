package com.monitoreo.aire.seguridad;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.monitoreo.aire.seguridad.AuthDtos.LoginRequest;
import com.monitoreo.aire.seguridad.AuthDtos.LoginResponse;
import com.monitoreo.aire.seguridad.AuthDtos.RegisterRequest;
import com.monitoreo.aire.seguridad.AuthDtos.UsuarioResponse;

@Service
public class AuthService {
    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwt;
    private final String dummyHash;

    public AuthService(UsuarioRepository usuarios, RolRepository roles, PasswordEncoder passwords, JwtEncoder jwt) {
        this.usuarios = usuarios;
        this.roles = roles;
        this.passwords = passwords;
        this.jwt = jwt;
        this.dummyHash = passwords.encode("credenciales-no-validas");
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        validarPassword(request.password());
        var encontrado = usuarios.findByEmailIgnoreCase(request.email().trim());
        boolean passwordValido = passwords.matches(request.password(),
                encontrado.map(Usuario::getPassword).orElse(dummyHash));
        Usuario usuario = encontrado.filter(Usuario::isActivo)
                .filter(u -> passwordValido)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas"));
        Instant ahora = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("monitoreo-aire").subject(usuario.getId().toString())
                .issuedAt(ahora).expiresAt(ahora.plus(1, ChronoUnit.HOURS)).build();
        String token = jwt.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new LoginResponse(token, UsuarioResponse.from(usuario));
    }

    @Transactional
    public UsuarioResponse register(RegisterRequest request) {
        validarPassword(request.password());
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (usuarios.existsByEmailIgnoreCase(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El correo ya está registrado");
        }
        Rol rol = roles.findByNombre("CONSULTA")
                .orElseThrow(() -> new IllegalStateException("No existe el rol CONSULTA"));
        try {
            return UsuarioResponse.from(usuarios.saveAndFlush(
                    new Usuario(request.nombre().trim(), email, passwords.encode(request.password()), rol)));
        } catch (DataIntegrityViolationException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                    && "usuario_email_key".equals(violation.getConstraintName())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "El correo ya está registrado");
            }
            throw ex;
        }
    }

    private void validarPassword(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña excede 72 bytes");
        }
    }
}
