package io.github.redsik15.turnos.common.error;

/** La operación choca con el estado actual de otro recurso (HTTP 409). */
public class ConflictoException extends RuntimeException {

    public ConflictoException(String mensaje) {
        super(mensaje);
    }
}
