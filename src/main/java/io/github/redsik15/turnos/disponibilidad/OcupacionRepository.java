package io.github.redsik15.turnos.disponibilidad;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Lee los intervalos ocupados de un profesional directamente de la tabla de turnos.
 * Se usa SQL liviano en lugar de la entidad Turno para que este módulo no dependa del módulo de turnos.
 */
@Repository
public class OcupacionRepository {

    private final JdbcClient jdbc;

    public OcupacionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Ocupacion> ocupadosDelProfesional(Long profesionalId, Instant desde, Instant hasta) {
        return jdbc.sql("""
                        select inicio, fin from turnos
                        where profesional_id = :profesionalId and estado <> 'CANCELADO'
                          and inicio < :hasta and fin > :desde
                        order by inicio
                        """)
                .param("profesionalId", profesionalId)
                .param("desde", desde.atOffset(java.time.ZoneOffset.UTC))
                .param("hasta", hasta.atOffset(java.time.ZoneOffset.UTC))
                .query((rs, n) -> new Ocupacion(
                        rs.getObject("inicio", OffsetDateTime.class).toInstant(),
                        rs.getObject("fin", OffsetDateTime.class).toInstant()))
                .list();
    }

    public record Ocupacion(Instant inicio, Instant fin) {
    }
}
