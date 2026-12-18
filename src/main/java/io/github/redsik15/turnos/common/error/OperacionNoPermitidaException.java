package io.github.redsik15.turnos.common.error;

/** El usuario está autenticado pero no puede operar sobre este recurso concreto (HTTP 403). */
public class OperacionNoPermitidaException extends RuntimeException {

    public OperacionNoPermitidaException(String mensaje) {
        super(mensaje);
    }
}
