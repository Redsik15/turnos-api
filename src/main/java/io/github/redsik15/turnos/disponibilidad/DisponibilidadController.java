package io.github.redsik15.turnos.disponibilidad;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/profesionales/{profesionalId}/disponibilidad")
@Tag(name = "Disponibilidad", description = "Horarios libres para reservar")
public class DisponibilidadController {

    private final DisponibilidadService disponibilidadService;

    public DisponibilidadController(DisponibilidadService disponibilidadService) {
        this.disponibilidadService = disponibilidadService;
    }

    @GetMapping
    @Operation(summary = "Horarios libres de un profesional",
            description = "Público. Devuelve los inicios posibles para el servicio en la fecha indicada, "
                    + "respetando horarios de atención, bloqueos, turnos ya reservados y la hora actual. "
                    + "Los horarios se expresan en America/Montevideo.")
    public DisponibilidadResponse disponibilidad(
            @PathVariable Long profesionalId,
            @Parameter(description = "Fecha a consultar (YYYY-MM-DD)", example = "2027-03-02")
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            @Parameter(description = "Servicio a reservar (define la duración)", example = "1")
            @RequestParam Long servicioId) {
        return disponibilidadService.consultar(profesionalId, fecha, servicioId);
    }
}
