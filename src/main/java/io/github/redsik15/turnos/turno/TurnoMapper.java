package io.github.redsik15.turnos.turno;

import io.github.redsik15.turnos.common.config.AppProperties;
import io.github.redsik15.turnos.turno.TurnoDtos.Persona;
import io.github.redsik15.turnos.turno.TurnoDtos.ServicioResumen;
import io.github.redsik15.turnos.turno.TurnoDtos.TurnoResponse;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import org.springframework.stereotype.Component;

/** Convierte entidades a DTOs, expresando las fechas en la zona horaria del negocio. */
@Component
public class TurnoMapper {

    private final ZoneId zona;

    public TurnoMapper(AppProperties properties) {
        this.zona = properties.zonaHoraria();
    }

    public TurnoResponse aResponse(Turno t) {
        return new TurnoResponse(
                t.getId(),
                t.getEstado(),
                local(t.getInicio()),
                local(t.getFin()),
                t.getPrecio(),
                "UYU",
                t.getNotas(),
                new Persona(t.getCliente().getId(), t.getCliente().getNombre()),
                new Persona(t.getProfesional().getId(), t.getProfesional().getNombre()),
                new ServicioResumen(t.getServicio().getId(), t.getServicio().getNombre(),
                        t.getServicio().getDuracionMinutos()),
                local(t.getCreatedAt()),
                local(t.getUpdatedAt()));
    }

    private OffsetDateTime local(Instant instante) {
        return instante == null ? null : instante.atZone(zona).toOffsetDateTime();
    }
}
