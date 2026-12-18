package io.github.redsik15.turnos.servicio;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public final class ServicioDtos {

    private ServicioDtos() {
    }

    @Schema(description = "Alta o modificación de un servicio")
    public record ServicioRequest(
            @Schema(example = "Corte + barba") @NotBlank @Size(max = 120) String nombre,
            @Schema(example = "Corte a máquina y tijera, perfilado de barba con navaja") @Size(max = 500) String descripcion,
            @Schema(example = "45", description = "Duración en minutos") @NotNull @Min(5) @Max(480) Integer duracionMinutos,
            @Schema(example = "750.00", description = "Precio en pesos uruguayos (UYU)")
            @NotNull @DecimalMin("0.0") @Digits(integer = 8, fraction = 2) BigDecimal precio,
            @Schema(example = "true", description = "Si se omite, se asume true") Boolean activo) {
    }

    @Schema(description = "Servicio ofrecido por la barbería")
    public record ServicioResponse(
            @Schema(example = "1") Long id,
            @Schema(example = "Corte + barba") String nombre,
            String descripcion,
            @Schema(example = "45") int duracionMinutos,
            @Schema(example = "750.00") BigDecimal precio,
            @Schema(example = "UYU") String moneda,
            boolean activo) {

        public static ServicioResponse de(Servicio s) {
            return new ServicioResponse(s.getId(), s.getNombre(), s.getDescripcion(), s.getDuracionMinutos(),
                    s.getPrecio(), "UYU", s.isActivo());
        }
    }
}
