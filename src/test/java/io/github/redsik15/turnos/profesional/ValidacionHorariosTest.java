package io.github.redsik15.turnos.profesional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.redsik15.turnos.common.error.ReglaNegocioException;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.HorarioDto;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class ValidacionHorariosTest {

    private static HorarioDto h(DiaSemana dia, int desde, int hasta) {
        return new HorarioDto(dia, LocalTime.of(desde, 0), LocalTime.of(hasta, 0));
    }

    @Test
    void variosBloquesPorDiaSinSuperposicionSonValidos() {
        assertThatCode(() -> ProfesionalService.validarSinSuperposicion(List.of(
                h(DiaSemana.LUNES, 14, 19), h(DiaSemana.LUNES, 9, 13), h(DiaSemana.MARTES, 9, 19))))
                .doesNotThrowAnyException();
    }

    @Test
    void bloquesPegadosNoSeSuperponen() {
        assertThatCode(() -> ProfesionalService.validarSinSuperposicion(List.of(
                h(DiaSemana.LUNES, 9, 13), h(DiaSemana.LUNES, 13, 15))))
                .doesNotThrowAnyException();
    }

    @Test
    void bloquesSuperpuestosElMismoDiaSonRechazados() {
        assertThatThrownBy(() -> ProfesionalService.validarSinSuperposicion(List.of(
                h(DiaSemana.LUNES, 9, 13), h(DiaSemana.LUNES, 12, 15))))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("LUNES");
    }

    @Test
    void diaSemanaSeMapeaDesdeDayOfWeek() {
        assertThat(DiaSemana.de(DayOfWeek.SUNDAY)).isEqualTo(DiaSemana.DOMINGO);
        assertThat(DiaSemana.MIERCOLES.toDayOfWeek()).isEqualTo(DayOfWeek.WEDNESDAY);
    }
}
