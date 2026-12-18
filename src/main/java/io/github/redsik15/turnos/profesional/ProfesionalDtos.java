package io.github.redsik15.turnos.profesional;

import io.github.redsik15.turnos.servicio.ServicioDtos.ServicioResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

public final class ProfesionalDtos {

    private ProfesionalDtos() {
    }

    @Schema(description = "Alta de un profesional: crea también su usuario con rol PROFESIONAL")
    public record CrearProfesionalRequest(
            @Schema(example = "Nico Rodríguez") @NotBlank @Size(max = 120) String nombre,
            @Schema(example = "nico@barberia.uy") @NotBlank @Email @Size(max = 255) String email,
            @Schema(example = "claveNico123") @NotBlank @Size(min = 8, max = 72) String password,
            @Schema(example = "Especialista en fades y barba clásica") @Size(max = 500) String bio,
            @Schema(example = "[1, 2]") @NotNull Set<Long> servicioIds) {
    }

    @Schema(description = "Modificación de un profesional")
    public record ActualizarProfesionalRequest(
            @Schema(example = "Nico Rodríguez") @NotBlank @Size(max = 120) String nombre,
            @Size(max = 500) String bio,
            @Schema(example = "[1, 2, 3]") @NotNull Set<Long> servicioIds,
            @Schema(example = "true") @NotNull Boolean activo) {
    }

    @Schema(description = "Profesional con los servicios que ofrece")
    public record ProfesionalResponse(
            @Schema(example = "1") Long id,
            @Schema(example = "Nico Rodríguez") String nombre,
            String bio,
            boolean activo,
            List<ServicioResponse> servicios) {

        public static ProfesionalResponse de(Profesional p) {
            return new ProfesionalResponse(p.getId(), p.getNombre(), p.getBio(), p.isActivo(),
                    p.getServiciosOrdenados().stream().map(ServicioResponse::de).toList());
        }
    }

    @Schema(description = "Bloque de atención semanal")
    public record HorarioDto(
            @Schema(example = "MARTES") @NotNull DiaSemana diaSemana,
            @Schema(example = "09:00", type = "string", pattern = "HH:mm") @NotNull LocalTime horaInicio,
            @Schema(example = "13:00", type = "string", pattern = "HH:mm") @NotNull LocalTime horaFin) {

        @Schema(hidden = true)
        @AssertTrue(message = "horaInicio debe ser anterior a horaFin")
        public boolean isRangoValido() {
            return horaInicio == null || horaFin == null || horaInicio.isBefore(horaFin);
        }

        public static HorarioDto de(HorarioLaboral h) {
            return new HorarioDto(h.getDiaSemana(), h.getHoraInicio(), h.getHoraFin());
        }
    }

    @Schema(description = "Agenda semanal completa: reemplaza todos los bloques existentes")
    public record HorariosRequest(@NotNull @Size(max = 50) List<@Valid @NotNull HorarioDto> horarios) {
    }

    @Schema(description = "Período sin atención. Las fechas se interpretan en hora de Montevideo.")
    public record BloqueoRequest(
            @Schema(example = "2027-01-02T00:00:00") @NotNull LocalDateTime desde,
            @Schema(example = "2027-01-10T00:00:00") @NotNull LocalDateTime hasta,
            @Schema(example = "Vacaciones") @NotBlank @Size(max = 200) String motivo) {

        @Schema(hidden = true)
        @AssertTrue(message = "desde debe ser anterior a hasta")
        public boolean isRangoValido() {
            return desde == null || hasta == null || desde.isBefore(hasta);
        }
    }

    @Schema(description = "Período sin atención")
    public record BloqueoResponse(
            Long id,
            @Schema(example = "2027-01-02T00:00:00-03:00") OffsetDateTime desde,
            @Schema(example = "2027-01-10T00:00:00-03:00") OffsetDateTime hasta,
            @Schema(example = "Vacaciones") String motivo) {
    }
}
