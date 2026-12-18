package io.github.redsik15.turnos.common.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuración propia de la aplicación (prefijo {@code app}).
 * Se valida al arrancar: si falta algo crítico, la app no levanta.
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @NotNull ZoneId zonaHoraria,
        @Valid @NotNull Reservas reservas,
        @Valid @NotNull Jwt jwt,
        @Valid @NotNull Admin admin) {

    public record Reservas(@NotNull Duration ventanaCancelacion, @NotNull Duration granularidad) {
    }

    public record Jwt(
            @NotBlank @Size(min = 32, message = "debe tener al menos 32 caracteres (HS256)") String secret,
            @NotBlank String issuer,
            @NotNull Duration expiracion) {
    }

    public record Admin(@NotBlank @Email String email, @NotBlank @Size(min = 8) String password, @NotBlank String nombre) {
    }
}
