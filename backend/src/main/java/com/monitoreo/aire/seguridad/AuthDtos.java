package com.monitoreo.aire.seguridad;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {
    private AuthDtos() {}

    public record LoginRequest(
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Size(max = 72) String password) {}

    public record RegisterRequest(
            @NotBlank @Size(max = 100) String nombre,
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Size(min = 8, max = 72) String password) {}

    public record UsuarioResponse(Integer id, String nombre, String email, String rol) {
        public static UsuarioResponse from(Usuario usuario) {
            return new UsuarioResponse(usuario.getId(), usuario.getNombre(), usuario.getEmail(),
                    usuario.getRol().getNombre().equals("ADMINISTRADOR") ? "ADMIN" : usuario.getRol().getNombre());
        }
    }

    public record LoginResponse(String token, UsuarioResponse usuario) {}
    public record ErrorResponse(int status, String error) {}
}
