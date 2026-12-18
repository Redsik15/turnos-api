package io.github.redsik15.turnos.common.error;

/** Email o contraseña incorrectos (HTTP 401). */
public class CredencialesInvalidasException extends RuntimeException {

    public CredencialesInvalidasException() {
        super("Email o contraseña incorrectos");
    }
}
