package io.github.redsik15.turnos.turno;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.redsik15.turnos.auth.Rol;
import io.github.redsik15.turnos.auth.Usuario;
import io.github.redsik15.turnos.common.error.ConflictoException;
import io.github.redsik15.turnos.common.error.ReglaNegocioException;
import io.github.redsik15.turnos.profesional.Profesional;
import io.github.redsik15.turnos.servicio.Servicio;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Reglas del ciclo de vida del turno, sin Spring ni base de datos. */
class TurnoTest {

    private static final Instant INICIO = Instant.parse("2030-03-04T13:00:00Z"); // 10:00 en Montevideo
    private static final Duration VENTANA = Duration.ofHours(2);

    private Turno turno;

    @BeforeEach
    void setUp() {
        Servicio servicio = new Servicio("Corte", null, 30, new BigDecimal("550.00"));
        Usuario cliente = new Usuario("cliente@test.uy", "hash", "Cliente", Rol.CLIENTE);
        Usuario usuarioProfesional = new Usuario("pro@test.uy", "hash", "Pro", Rol.PROFESIONAL);
        Profesional profesional = new Profesional(usuarioProfesional, "Pro", null, List.of(servicio));
        turno = new Turno(cliente, profesional, servicio, INICIO, INICIO.plus(Duration.ofMinutes(30)), null);
    }

    @Test
    void nuevoTurnoQuedaReservadoConElPrecioDelServicio() {
        assertThat(turno.getEstado()).isEqualTo(EstadoTurno.RESERVADO);
        assertThat(turno.getPrecio()).isEqualByComparingTo("550.00");
    }

    @Nested
    class Cancelar {

        @Test
        void clientePuedeCancelarAntesDeLaVentana() {
            turno.cancelar(INICIO.minus(Duration.ofHours(3)), VENTANA, false);

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
        }

        @Test
        void clientePuedeCancelarJustoEnElLimiteDeLaVentana() {
            turno.cancelar(INICIO.minus(VENTANA), VENTANA, false);

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
        }

        @Test
        void clienteNoPuedeCancelarDentroDeLaVentana() {
            Instant unaHoraAntes = INICIO.minus(Duration.ofHours(1));

            assertThatThrownBy(() -> turno.cancelar(unaHoraAntes, VENTANA, false))
                    .isInstanceOf(ReglaNegocioException.class)
                    .hasMessageContaining("2 h antes");
            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.RESERVADO);
        }

        @Test
        void staffPuedeCancelarDentroDeLaVentana() {
            turno.cancelar(INICIO.minus(Duration.ofMinutes(10)), VENTANA, true);

            assertThat(turno.getEstado()).isEqualTo(EstadoTurno.CANCELADO);
        }

        @Test
        void noSePuedeCancelarDosVeces() {
            turno.cancelar(INICIO.minus(Duration.ofDays(1)), VENTANA, false);

            assertThatThrownBy(() -> turno.cancelar(INICIO.minus(Duration.ofDays(1)), VENTANA, false))
                    .isInstanceOf(ConflictoException.class);
        }

        @Test
        void ventanaEnMinutosSeInformaEnMinutos() {
            assertThatThrownBy(() -> turno.cancelar(INICIO.minus(Duration.ofMinutes(10)), Duration.ofMinutes(90), false))
                    .hasMessageContaining("90 min");
        }
    }

    @Nested
    class RegistrarAsistencia {

        @ParameterizedTest
        @EnumSource(value = EstadoTurno.class, names = {"COMPLETADO", "AUSENTE"})
        void profesionalRegistraResultadoUnaVezEmpezado(EstadoTurno resultado) {
            turno.registrarAsistencia(resultado, INICIO.plus(Duration.ofMinutes(5)));

            assertThat(turno.getEstado()).isEqualTo(resultado);
            assertThat(resultado.esFinal()).isTrue();
        }

        @Test
        void noSePuedeMarcarAntesDelInicio() {
            assertThatThrownBy(() -> turno.registrarAsistencia(EstadoTurno.COMPLETADO, INICIO.minusSeconds(1)))
                    .isInstanceOf(ReglaNegocioException.class);
        }

        @ParameterizedTest
        @EnumSource(value = EstadoTurno.class, names = {"RESERVADO", "CANCELADO"})
        void soloAdmiteCompletadoOAusente(EstadoTurno invalido) {
            assertThatThrownBy(() -> turno.registrarAsistencia(invalido, INICIO.plusSeconds(60)))
                    .isInstanceOf(ReglaNegocioException.class);
        }

        @Test
        void turnoCanceladoNoSePuedeMarcar() {
            turno.cancelar(INICIO.minus(Duration.ofDays(1)), VENTANA, false);

            assertThatThrownBy(() -> turno.registrarAsistencia(EstadoTurno.COMPLETADO, INICIO.plusSeconds(60)))
                    .isInstanceOf(ConflictoException.class);
        }
    }

    @Test
    void inicioDebeSerAnteriorAFin() {
        assertThatThrownBy(() -> new Turno(turno.getCliente(), turno.getProfesional(), turno.getServicio(), INICIO,
                INICIO, null)).isInstanceOf(IllegalArgumentException.class);
    }
}
