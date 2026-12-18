package io.github.redsik15.turnos.turno;

import io.github.redsik15.turnos.auth.UsuarioActual;
import io.github.redsik15.turnos.turno.TurnoDtos.TurnoResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Agenda del profesional", description = "Turnos del profesional autenticado")
public class AgendaController {

    private final TurnoService turnoService;

    public AgendaController(TurnoService turnoService) {
        this.turnoService = turnoService;
    }

    @GetMapping("/api/v1/profesionales/me/agenda")
    @PreAuthorize("hasRole('PROFESIONAL')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Mi agenda", description = "Solo PROFESIONAL. Turnos (en cualquier estado) entre dos fechas "
            + "inclusive, ordenados por hora. Por defecto: desde hoy y por 7 días. Máximo 62 días.")
    public List<TurnoResponse> agenda(
            @Parameter(description = "Fecha inicial (YYYY-MM-DD)", example = "2027-03-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @Parameter(description = "Fecha final inclusive (YYYY-MM-DD)", example = "2027-03-07")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @AuthenticationPrincipal Jwt jwt) {
        return turnoService.agenda(UsuarioActual.desde(jwt), desde, hasta);
    }
}
