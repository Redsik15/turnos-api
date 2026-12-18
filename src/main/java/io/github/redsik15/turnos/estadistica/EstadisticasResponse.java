package io.github.redsik15.turnos.estadistica;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Schema(description = "Indicadores del negocio para el panel de administración")
public record EstadisticasResponse(
        @Schema(description = "Cantidad de turnos por estado", example = "{\"RESERVADO\": 12, \"COMPLETADO\": 30, \"CANCELADO\": 4, \"AUSENTE\": 1}")
        Map<String, Long> turnosPorEstado,
        @Schema(description = "Ingresos estimados por mes: suma de precios de turnos RESERVADOS y COMPLETADOS")
        List<IngresoMensual> ingresosPorMes,
        @Schema(description = "Profesional con más turnos no cancelados (null si no hay turnos)")
        ProfesionalDestacado profesionalMasReservado) {

    public record IngresoMensual(
            @Schema(example = "2027-03") String mes,
            @Schema(example = "42") long turnos,
            @Schema(example = "31500.00") BigDecimal ingresos,
            @Schema(example = "UYU") String moneda) {
    }

    public record ProfesionalDestacado(
            @Schema(example = "1") Long id,
            @Schema(example = "Nico Rodríguez") String nombre,
            @Schema(example = "27") long turnos) {
    }
}
