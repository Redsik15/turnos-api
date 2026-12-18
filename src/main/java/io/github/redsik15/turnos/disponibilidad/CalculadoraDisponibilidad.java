package io.github.redsik15.turnos.disponibilidad;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * Lógica pura (sin Spring ni base de datos) que decide qué horarios están libres y si un turno
 * puntual es reservable. Es el corazón del dominio, por eso se testea de forma aislada.
 */
public final class CalculadoraDisponibilidad {

    private final Duration granularidad;

    public CalculadoraDisponibilidad(Duration granularidad) {
        Objects.requireNonNull(granularidad, "granularidad");
        if (granularidad.isZero() || granularidad.isNegative()) {
            throw new IllegalArgumentException("La granularidad debe ser positiva");
        }
        this.granularidad = granularidad;
    }

    /** Bloque de atención de un día concreto (ej: 09:00-13:00). */
    public record BloqueHorario(LocalTime inicio, LocalTime fin) {
        public Intervalo en(LocalDate fecha) {
            return new Intervalo(fecha.atTime(inicio), fecha.atTime(fin));
        }
    }

    /**
     * Calcula los inicios posibles para un servicio de la duración dada en una fecha.
     *
     * @param fecha     día a consultar
     * @param duracion  duración del servicio
     * @param bloques   bloques de atención del profesional para ese día de la semana
     * @param bloqueos  períodos sin atención (vacaciones, feriados)
     * @param ocupados  turnos ya tomados (no cancelados)
     * @param ahora     momento actual: no se ofrecen horarios pasados
     */
    public List<Intervalo> slotsLibres(LocalDate fecha, Duration duracion, Collection<BloqueHorario> bloques,
            Collection<Intervalo> bloqueos, Collection<Intervalo> ocupados, LocalDateTime ahora) {
        List<Intervalo> libres = new ArrayList<>();
        bloques.stream()
                .map(b -> b.en(fecha))
                .sorted((a, b) -> a.inicio().compareTo(b.inicio()))
                .forEach(bloque -> {
                    for (LocalDateTime t = bloque.inicio(); !t.plus(duracion).isAfter(bloque.fin()); t = t.plus(granularidad)) {
                        Intervalo candidato = Intervalo.de(t, duracion);
                        if (!t.isBefore(ahora) && libre(candidato, bloqueos, ocupados)) {
                            libres.add(candidato);
                        }
                    }
                });
        return libres;
    }

    /** Motivo por el que un turno puntual no se puede reservar, o {@link Resultado#OK}. */
    public Resultado validar(Intervalo turno, Collection<BloqueHorario> bloquesDelDia, Collection<Intervalo> bloqueos,
            Collection<Intervalo> ocupados, LocalDateTime ahora) {
        if (turno.inicio().isBefore(ahora)) {
            return Resultado.EN_EL_PASADO;
        }
        LocalDate fecha = turno.inicio().toLocalDate();
        boolean dentroDeHorario = bloquesDelDia.stream().anyMatch(b -> b.en(fecha).contiene(turno));
        if (!dentroDeHorario) {
            return Resultado.FUERA_DE_HORARIO;
        }
        if (bloqueos.stream().anyMatch(turno::seSuperponeCon)) {
            return Resultado.BLOQUEADO;
        }
        if (ocupados.stream().anyMatch(turno::seSuperponeCon)) {
            return Resultado.SUPERPUESTO;
        }
        return Resultado.OK;
    }

    private static boolean libre(Intervalo candidato, Collection<Intervalo> bloqueos, Collection<Intervalo> ocupados) {
        return bloqueos.stream().noneMatch(candidato::seSuperponeCon)
                && ocupados.stream().noneMatch(candidato::seSuperponeCon);
    }

    public enum Resultado {
        OK,
        EN_EL_PASADO,
        FUERA_DE_HORARIO,
        BLOQUEADO,
        SUPERPUESTO
    }
}
