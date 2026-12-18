package io.github.redsik15.turnos.turno;

/**
 * Ciclo de vida de un turno.
 * <pre>
 * RESERVADO ──cancelar──▶ CANCELADO
 *     │
 *     ├──marcar (profesional/admin)──▶ COMPLETADO
 *     └──marcar (profesional/admin)──▶ AUSENTE
 * </pre>
 * CANCELADO, COMPLETADO y AUSENTE son estados finales.
 */
public enum EstadoTurno {
    RESERVADO,
    CANCELADO,
    COMPLETADO,
    AUSENTE;

    public boolean esFinal() {
        return this != RESERVADO;
    }
}
