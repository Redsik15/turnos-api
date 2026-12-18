package io.github.redsik15.turnos.estadistica;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Estadísticas", description = "Indicadores para el administrador")
public class EstadisticasController {

    private final EstadisticasService estadisticasService;

    public EstadisticasController(EstadisticasService estadisticasService) {
        this.estadisticasService = estadisticasService;
    }

    @GetMapping("/api/v1/admin/estadisticas")
    @PreAuthorize("hasRole('ADMIN')")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Estadísticas generales",
            description = "Solo ADMIN. Turnos por estado, ingresos estimados por mes (UYU) y profesional más reservado.")
    public EstadisticasResponse estadisticas() {
        return estadisticasService.calcular();
    }
}
