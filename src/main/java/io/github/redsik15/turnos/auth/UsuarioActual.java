package io.github.redsik15.turnos.auth;

import java.util.List;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Vista mínima del usuario autenticado, construida a partir de los claims del JWT
 * (sin ir a la base en cada request).
 */
public record UsuarioActual(Long id, String email, Rol rol) {

    public static UsuarioActual desde(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList(JwtService.CLAIM_ROLES);
        return new UsuarioActual(Long.valueOf(jwt.getSubject()), jwt.getClaimAsString(JwtService.CLAIM_EMAIL),
                Rol.valueOf(roles.getFirst()));
    }

    public boolean esAdmin() {
        return rol == Rol.ADMIN;
    }

    public boolean esProfesional() {
        return rol == Rol.PROFESIONAL;
    }
}
