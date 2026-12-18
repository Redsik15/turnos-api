package io.github.redsik15.turnos.auth;

/** Roles del sistema. Se publican en el claim {@code roles} del JWT. */
public enum Rol {
    CLIENTE,
    PROFESIONAL,
    ADMIN
}
