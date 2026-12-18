package io.github.redsik15.turnos.common.error;

/** El recurso pedido no existe (HTTP 404). */
public class RecursoNoEncontradoException extends RuntimeException {

    public RecursoNoEncontradoException(String recurso, Object id) {
        super("%s %s no encontrado".formatted(recurso, id));
    }
}
