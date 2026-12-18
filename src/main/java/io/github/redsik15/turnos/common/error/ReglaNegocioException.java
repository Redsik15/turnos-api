package io.github.redsik15.turnos.common.error;

/** El pedido es válido sintácticamente pero viola una regla del negocio (HTTP 422). */
public class ReglaNegocioException extends RuntimeException {

    public ReglaNegocioException(String mensaje) {
        super(mensaje);
    }
}
