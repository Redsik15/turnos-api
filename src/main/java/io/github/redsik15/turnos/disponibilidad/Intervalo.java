package io.github.redsik15.turnos.disponibilidad;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;

/** Intervalo semiabierto [inicio, fin) en hora local de negocio. */
public record Intervalo(LocalDateTime inicio, LocalDateTime fin) {

    public Intervalo {
        Objects.requireNonNull(inicio, "inicio");
        Objects.requireNonNull(fin, "fin");
        if (!inicio.isBefore(fin)) {
            throw new IllegalArgumentException("inicio debe ser anterior a fin");
        }
    }

    public static Intervalo de(LocalDateTime inicio, Duration duracion) {
        return new Intervalo(inicio, inicio.plus(duracion));
    }

    /** Dos intervalos semiabiertos se superponen si cada uno empieza antes de que termine el otro. */
    public boolean seSuperponeCon(Intervalo otro) {
        return inicio.isBefore(otro.fin) && otro.inicio.isBefore(fin);
    }

    public boolean contiene(Intervalo otro) {
        return !otro.inicio.isBefore(inicio) && !otro.fin.isAfter(fin);
    }
}
