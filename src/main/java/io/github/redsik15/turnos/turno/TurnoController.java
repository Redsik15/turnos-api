package io.github.redsik15.turnos.turno;

import io.github.redsik15.turnos.auth.UsuarioActual;
import io.github.redsik15.turnos.common.web.PaginaResponse;
import io.github.redsik15.turnos.turno.TurnoDtos.CambioEstadoRequest;
import io.github.redsik15.turnos.turno.TurnoDtos.ReservaRequest;
import io.github.redsik15.turnos.turno.TurnoDtos.TurnoResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/turnos")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Turnos", description = "Reserva, consulta, cancelación y seguimiento de turnos")
public class TurnoController {

    private final TurnoService turnoService;

    public TurnoController(TurnoService turnoService) {
        this.turnoService = turnoService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CLIENTE')")
    @Operation(summary = "Reservar turno", description = "Solo CLIENTE. El horario debe estar dentro de la agenda "
            + "del profesional, fuera de bloqueos, en el futuro y sin superponerse con otros turnos.")
    @ApiResponse(responseCode = "201", description = "Turno reservado")
    @ApiResponse(responseCode = "409", description = "El horario ya está ocupado (profesional o cliente)")
    @ApiResponse(responseCode = "422", description = "Viola una regla de agenda (pasado, fuera de horario, bloqueo)")
    public TurnoResponse reservar(@Valid @RequestBody ReservaRequest request, @AuthenticationPrincipal Jwt jwt) {
        return turnoService.reservar(UsuarioActual.desde(jwt), request);
    }

    @GetMapping("/mios")
    @PreAuthorize("hasRole('CLIENTE')")
    @Operation(summary = "Mis turnos", description = "Solo CLIENTE. Paginado, del más reciente al más antiguo.")
    public PaginaResponse<TurnoResponse> misTurnos(
            @RequestParam(required = false) EstadoTurno estado,
            @ParameterObject @PageableDefault(size = 20, sort = "inicio", direction = Sort.Direction.DESC)
            Pageable pageable,
            @AuthenticationPrincipal Jwt jwt) {
        return turnoService.misTurnos(UsuarioActual.desde(jwt).id(), estado, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtener turno", description = "Visible para su cliente, su profesional o un admin.")
    public TurnoResponse obtener(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return turnoService.obtener(id, UsuarioActual.desde(jwt));
    }

    @PatchMapping("/{id}/cancelar")
    @Operation(summary = "Cancelar turno", description = "El cliente puede cancelar hasta 2 h antes (configurable). "
            + "El profesional del turno y los admins pueden cancelar siempre.")
    @ApiResponse(responseCode = "200", description = "Turno cancelado")
    @ApiResponse(responseCode = "409", description = "El turno no está RESERVADO")
    @ApiResponse(responseCode = "422", description = "Fuera de la ventana de cancelación")
    public TurnoResponse cancelar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return turnoService.cancelar(id, UsuarioActual.desde(jwt));
    }

    @PatchMapping("/{id}/estado")
    @PreAuthorize("hasAnyRole('PROFESIONAL', 'ADMIN')")
    @Operation(summary = "Registrar asistencia", description = "PROFESIONAL (solo sus turnos) o ADMIN. "
            + "Marca un turno ya iniciado como COMPLETADO o AUSENTE.")
    public TurnoResponse registrarAsistencia(@PathVariable Long id, @Valid @RequestBody CambioEstadoRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return turnoService.registrarAsistencia(id, request.estado(), UsuarioActual.desde(jwt));
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Buscar turnos", description = "Solo ADMIN. Filtros opcionales combinables y paginación.")
    public PaginaResponse<TurnoResponse> buscar(
            @RequestParam(required = false) EstadoTurno estado,
            @RequestParam(required = false) Long profesionalId,
            @RequestParam(required = false) Long clienteId,
            @Parameter(description = "Desde esta fecha inclusive (YYYY-MM-DD)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @Parameter(description = "Hasta esta fecha inclusive (YYYY-MM-DD)")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            @ParameterObject @PageableDefault(size = 20, sort = "inicio", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return turnoService.buscar(estado, profesionalId, clienteId, desde, hasta, pageable);
    }
}
