package io.github.redsik15.turnos.disponibilidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class IntervaloTest {

    private static Intervalo de(int desde, int hasta) {
        return new Intervalo(LocalDateTime.of(2030, 3, 4, desde, 0), LocalDateTime.of(2030, 3, 4, hasta, 0));
    }

    @ParameterizedTest(name = "[10-12) vs [{0}-{1}) -> {2}")
    @CsvSource({
        "8, 10, false",  // termina justo cuando empieza
        "12, 14, false", // empieza justo cuando termina
        "9, 11, true",
        "11, 13, true",
        "10, 12, true",
        "9, 13, true",   // lo contiene
        "10, 11, true"   // contenido
    })
    void seSuperponeConRespetaIntervalosSemiabiertos(int desde, int hasta, boolean esperado) {
        assertThat(de(10, 12).seSuperponeCon(de(desde, hasta))).isEqualTo(esperado);
        assertThat(de(desde, hasta).seSuperponeCon(de(10, 12))).isEqualTo(esperado);
    }

    @Test
    void contieneIncluyeLosBordes() {
        assertThat(de(9, 13).contiene(de(9, 13))).isTrue();
        assertThat(de(9, 13).contiene(de(12, 14))).isFalse();
    }

    @Test
    void inicioDebeSerAnteriorAFin() {
        assertThatThrownBy(() -> de(10, 10)).isInstanceOf(IllegalArgumentException.class);
    }
}
