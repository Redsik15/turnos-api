package io.github.redsik15.turnos.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** DTOs de entrada y salida del módulo de autenticación. */
public final class AuthDtos {

    private AuthDtos() {
    }

    @Schema(description = "Datos para registrarse como cliente")
    public record RegistroRequest(
            @Schema(example = "Martina Pérez") @NotBlank @Size(max = 120) String nombre,
            @Schema(example = "martina@example.com") @NotBlank @Email @Size(max = 255) String email,
            @Schema(example = "unaClaveSegura1", minLength = 8) @NotBlank @Size(min = 8, max = 72) String password) {
    }

    @Schema(description = "Credenciales de acceso")
    public record LoginRequest(
            @Schema(example = "cliente@turnos.local") @NotBlank @Email String email,
            @Schema(example = "cliente123") @NotBlank String password) {
    }

    @Schema(description = "Token de acceso emitido")
    public record TokenResponse(
            @Schema(description = "JWT a enviar como 'Authorization: Bearer <token>'") String accessToken,
            @Schema(example = "Bearer") String tokenType,
            @Schema(example = "28800") long expiresIn,
            Instant expiresAt,
            UsuarioResponse usuario) {
    }

    @Schema(description = "Usuario del sistema")
    public record UsuarioResponse(
            @Schema(example = "3") Long id,
            @Schema(example = "Martina Pérez") String nombre,
            @Schema(example = "martina@example.com") String email,
            @Schema(example = "CLIENTE") Rol rol) {

        public static UsuarioResponse de(Usuario usuario) {
            return new UsuarioResponse(usuario.getId(), usuario.getNombre(), usuario.getEmail(), usuario.getRol());
        }
    }
}
