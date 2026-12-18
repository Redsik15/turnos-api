package io.github.redsik15.turnos.profesional;

import io.github.redsik15.turnos.auth.UsuarioActual;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.ActualizarProfesionalRequest;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.BloqueoRequest;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.BloqueoResponse;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.CrearProfesionalRequest;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.HorarioDto;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.HorariosRequest;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.ProfesionalResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/profesionales")
@Tag(name = "Profesionales", description = "Profesionales, sus horarios de atención y bloqueos (vacaciones, feriados)")
public class ProfesionalController {

    private final ProfesionalService profesionalService;

    public ProfesionalController(ProfesionalService profesionalService) {
        this.profesionalService = profesionalService;
    }

    @GetMapping
    @Operation(summary = "Listar profesionales", description = "Público. Incluye los servicios que ofrece cada uno.")
    public List<ProfesionalResponse> listar(
            @Parameter(description = "Filtrar por profesionales que ofrecen este servicio")
            @RequestParam(required = false) Long servicioId) {
        return profesionalService.listar(servicioId, false);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obtener un profesional")
    public ProfesionalResponse obtener(@PathVariable Long id) {
        return profesionalService.obtener(id);
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('PROFESIONAL')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Mi perfil de profesional", description = "Solo PROFESIONAL.")
    public ProfesionalResponse yo(@AuthenticationPrincipal Jwt jwt) {
        return profesionalService.obtenerPorUsuario(UsuarioActual.desde(jwt).id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Crear profesional", description = "Solo ADMIN. Crea el usuario (rol PROFESIONAL) y su perfil.")
    public ProfesionalResponse crear(@Valid @RequestBody CrearProfesionalRequest request) {
        return profesionalService.crear(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Modificar profesional", description = "Solo ADMIN.")
    public ProfesionalResponse actualizar(@PathVariable Long id,
            @Valid @RequestBody ActualizarProfesionalRequest request) {
        return profesionalService.actualizar(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Dar de baja profesional", description = "Solo ADMIN. Baja lógica.")
    public void desactivar(@PathVariable Long id) {
        profesionalService.desactivar(id);
    }

    @GetMapping("/{id}/horarios")
    @Operation(summary = "Horarios de atención", description = "Público. Agenda semanal del profesional.")
    public List<HorarioDto> horarios(@PathVariable Long id) {
        return profesionalService.horarios(id);
    }

    @PutMapping("/{id}/horarios")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROFESIONAL')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Reemplazar horarios",
            description = "ADMIN o el propio profesional. Reemplaza la agenda semanal completa; "
                    + "se admiten varios bloques por día siempre que no se superpongan.")
    public List<HorarioDto> reemplazarHorarios(@PathVariable Long id, @Valid @RequestBody HorariosRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return profesionalService.reemplazarHorarios(id, request.horarios(), UsuarioActual.desde(jwt));
    }

    @GetMapping("/{id}/bloqueos")
    @PreAuthorize("hasAnyRole('ADMIN', 'PROFESIONAL')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Bloqueos vigentes", description = "Bloqueos que todavía no terminaron.")
    public List<BloqueoResponse> bloqueos(@PathVariable Long id) {
        return profesionalService.bloqueosVigentes(id);
    }

    @PostMapping("/{id}/bloqueos")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'PROFESIONAL')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Crear bloqueo",
            description = "ADMIN o el propio profesional. Falla con 409 si hay turnos reservados en el período.")
    public BloqueoResponse crearBloqueo(@PathVariable Long id, @Valid @RequestBody BloqueoRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        return profesionalService.crearBloqueo(id, request, UsuarioActual.desde(jwt));
    }

    @DeleteMapping("/{id}/bloqueos/{bloqueoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'PROFESIONAL')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Eliminar bloqueo", description = "ADMIN o el propio profesional.")
    public void eliminarBloqueo(@PathVariable Long id, @PathVariable Long bloqueoId,
            @AuthenticationPrincipal Jwt jwt) {
        profesionalService.eliminarBloqueo(id, bloqueoId, UsuarioActual.desde(jwt));
    }
}
