package io.github.redsik15.turnos.disponibilidad;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "Horarios libres de un profesional para un servicio en una fecha")
public record DisponibilidadResponse(
        @Schema(example = "1") Long profesionalId,
        @Schema(example = "2") Long servicioId,
        @Schema(example = "2027-03-02") LocalDate fecha,
        @Schema(example = "45") int duracionMinutos,
        @Schema(example = "America/Montevideo") String zonaHoraria,
        List<Slot> slots) {

    @Schema(description = "Horario reservable")
    public record Slot(
            @Schema(example = "2027-03-02T09:00:00-03:00") OffsetDateTime inicio,
            @Schema(example = "2027-03-02T09:45:00-03:00") OffsetDateTime fin) {
    }
}
