package io.github.redsik15.turnos.turno;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;

public final class TurnoDtos {

    private TurnoDtos() {
    }

    @Schema(description = "Pedido de reserva. 'inicio' se interpreta en hora de Montevideo.")
    public record ReservaRequest(
            @Schema(example = "1") @NotNull Long profesionalId,
            @Schema(example = "2") @NotNull Long servicioId,
            @Schema(example = "2027-03-02T10:00:00", description = "Fecha y hora local (America/Montevideo)")
            @NotNull LocalDateTime inicio,
            @Schema(example = "Prefiero degradé bajo") @Size(max = 500) String notas) {
    }

    @Schema(description = "Resultado de la atención")
    public record CambioEstadoRequest(
            @Schema(example = "COMPLETADO", allowableValues = {"COMPLETADO", "AUSENTE"}) @NotNull EstadoTurno estado) {
    }

    @Schema(description = "Turno")
    public record TurnoResponse(
            @Schema(example = "42") Long id,
            @Schema(example = "RESERVADO") EstadoTurno estado,
            @Schema(example = "2027-03-02T10:00:00-03:00") OffsetDateTime inicio,
            @Schema(example = "2027-03-02T10:45:00-03:00") OffsetDateTime fin,
            @Schema(example = "750.00") BigDecimal precio,
            @Schema(example = "UYU") String moneda,
            String notas,
            Persona cliente,
            Persona profesional,
            ServicioResumen servicio,
            OffsetDateTime creadoEn,
            OffsetDateTime actualizadoEn) {
    }

    public record Persona(@Schema(example = "3") Long id, @Schema(example = "Martina Pérez") String nombre) {
    }

    public record ServicioResumen(
            @Schema(example = "2") Long id,
            @Schema(example = "Corte + barba") String nombre,
            @Schema(example = "45") int duracionMinutos) {
    }
}
