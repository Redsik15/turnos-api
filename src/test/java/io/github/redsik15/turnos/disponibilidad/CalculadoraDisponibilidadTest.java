package io.github.redsik15.turnos.disponibilidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.redsik15.turnos.disponibilidad.CalculadoraDisponibilidad.BloqueHorario;
import io.github.redsik15.turnos.disponibilidad.CalculadoraDisponibilidad.Resultado;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CalculadoraDisponibilidadTest {

    private static final LocalDate LUNES = LocalDate.of(2030, 3, 4);
    private static final LocalDateTime DOMINGO_ANTERIOR = LUNES.minusDays(1).atTime(12, 0);
    private static final Duration MEDIA_HORA = Duration.ofMinutes(30);

    private final CalculadoraDisponibilidad calculadora = new CalculadoraDisponibilidad(Duration.ofMinutes(15));

    private static BloqueHorario bloque(int desde, int hasta) {
        return new BloqueHorario(LocalTime.of(desde, 0), LocalTime.of(hasta, 0));
    }

    private static Intervalo intervalo(int h1, int m1, int h2, int m2) {
        return new Intervalo(LUNES.atTime(h1, m1), LUNES.atTime(h2, m2));
    }

    private static List<LocalTime> inicios(List<Intervalo> slots) {
        return slots.stream().map(s -> s.inicio().toLocalTime()).toList();
    }

    @Nested
    @DisplayName("slotsLibres")
    class SlotsLibres {

        @Test
        void generaSlotsSegunGranularidadSinPasarseDelFinDelBloque() {
            List<Intervalo> slots = calculadora.slotsLibres(LUNES, MEDIA_HORA, List.of(bloque(9, 10)), List.of(),
                    List.of(), DOMINGO_ANTERIOR);

            assertThat(inicios(slots)).containsExactly(LocalTime.of(9, 0), LocalTime.of(9, 15), LocalTime.of(9, 30));
            assertThat(slots.getLast().fin()).isEqualTo(LUNES.atTime(10, 0));
        }

        @Test
        void recorreVariosBloquesDelDiaEnOrden() {
            List<Intervalo> slots = calculadora.slotsLibres(LUNES, Duration.ofHours(1),
                    List.of(bloque(14, 15), bloque(9, 10)), List.of(), List.of(), DOMINGO_ANTERIOR);

            assertThat(inicios(slots)).containsExactly(LocalTime.of(9, 0), LocalTime.of(14, 0));
        }

        @Test
        void excluyeSlotsQueSeSuperponenConTurnosOcupados() {
            List<Intervalo> slots = calculadora.slotsLibres(LUNES, MEDIA_HORA, List.of(bloque(9, 11)), List.of(),
                    List.of(intervalo(9, 30, 10, 0)), DOMINGO_ANTERIOR);

            // 9:00 termina justo cuando empieza el ocupado (intervalos semiabiertos): sigue libre.
            assertThat(inicios(slots)).containsExactly(LocalTime.of(9, 0), LocalTime.of(10, 0),
                    LocalTime.of(10, 15), LocalTime.of(10, 30));
        }

        @Test
        void excluyeSlotsDentroDeUnBloqueo() {
            List<Intervalo> slots = calculadora.slotsLibres(LUNES, MEDIA_HORA, List.of(bloque(9, 11)),
                    List.of(intervalo(9, 0, 10, 30)), List.of(), DOMINGO_ANTERIOR);

            assertThat(inicios(slots)).containsExactly(LocalTime.of(10, 30));
        }

        @Test
        void noOfreceHorariosPasados() {
            LocalDateTime ahora = LUNES.atTime(9, 20);

            List<Intervalo> slots = calculadora.slotsLibres(LUNES, MEDIA_HORA, List.of(bloque(9, 10)), List.of(),
                    List.of(), ahora);

            assertThat(inicios(slots)).containsExactly(LocalTime.of(9, 30));
        }

        @Test
        void sinHorarioLaboralNoHaySlots() {
            assertThat(calculadora.slotsLibres(LUNES, MEDIA_HORA, List.of(), List.of(), List.of(), DOMINGO_ANTERIOR))
                    .isEmpty();
        }

        @Test
        void servicioMasLargoQueElBloqueNoEntra() {
            assertThat(calculadora.slotsLibres(LUNES, Duration.ofMinutes(90), List.of(bloque(9, 10)), List.of(),
                    List.of(), DOMINGO_ANTERIOR)).isEmpty();
        }
    }

    @Nested
    @DisplayName("validar")
    class Validar {

        private final List<BloqueHorario> manianaYTarde = List.of(bloque(9, 13), bloque(14, 19));

        @Test
        void turnoDentroDelHorarioYLibreEsValido() {
            assertThat(calculadora.validar(intervalo(10, 0, 10, 45), manianaYTarde, List.of(), List.of(),
                    DOMINGO_ANTERIOR)).isEqualTo(Resultado.OK);
        }

        @Test
        void turnoEnElPasadoEsRechazado() {
            assertThat(calculadora.validar(intervalo(10, 0, 10, 30), manianaYTarde, List.of(), List.of(),
                    LUNES.atTime(10, 1))).isEqualTo(Resultado.EN_EL_PASADO);
        }

        @Test
        void turnoQueCruzaElCorteDelMediodiaEstaFueraDeHorario() {
            assertThat(calculadora.validar(intervalo(12, 45, 13, 15), manianaYTarde, List.of(), List.of(),
                    DOMINGO_ANTERIOR)).isEqualTo(Resultado.FUERA_DE_HORARIO);
        }

        @Test
        void turnoEnDiaSinAtencionEstaFueraDeHorario() {
            assertThat(calculadora.validar(intervalo(10, 0, 10, 30), List.of(), List.of(), List.of(),
                    DOMINGO_ANTERIOR)).isEqualTo(Resultado.FUERA_DE_HORARIO);
        }

        @Test
        void turnoDentroDeUnBloqueoEsRechazado() {
            assertThat(calculadora.validar(intervalo(10, 0, 10, 30), manianaYTarde,
                    List.of(new Intervalo(LUNES.atStartOfDay(), LUNES.plusDays(1).atStartOfDay())), List.of(),
                    DOMINGO_ANTERIOR)).isEqualTo(Resultado.BLOQUEADO);
        }

        @Test
        void turnoSuperpuestoConOtroEsRechazado() {
            assertThat(calculadora.validar(intervalo(10, 15, 10, 45), manianaYTarde, List.of(),
                    List.of(intervalo(10, 0, 10, 30)), DOMINGO_ANTERIOR)).isEqualTo(Resultado.SUPERPUESTO);
        }

        @Test
        void turnoPegadoAOtroNoSeSuperpone() {
            assertThat(calculadora.validar(intervalo(10, 30, 11, 0), manianaYTarde, List.of(),
                    List.of(intervalo(10, 0, 10, 30)), DOMINGO_ANTERIOR)).isEqualTo(Resultado.OK);
        }
    }

    @Test
    void granularidadDebeSerPositiva() {
        assertThatThrownBy(() -> new CalculadoraDisponibilidad(Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
