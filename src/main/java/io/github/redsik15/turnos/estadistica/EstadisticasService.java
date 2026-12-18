package io.github.redsik15.turnos.estadistica;

import io.github.redsik15.turnos.common.config.AppProperties;
import io.github.redsik15.turnos.estadistica.EstadisticasResponse.IngresoMensual;
import io.github.redsik15.turnos.estadistica.EstadisticasResponse.ProfesionalDestacado;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consultas de agregación. Se escriben en SQL porque son reportes: no necesitan entidades
 * y PostgreSQL hace el trabajo pesado (agrupar por mes en la zona horaria del negocio).
 */
@Service
public class EstadisticasService {

    private static final List<String> ESTADOS = List.of("RESERVADO", "COMPLETADO", "CANCELADO", "AUSENTE");

    private final JdbcClient jdbc;
    private final String zona;

    public EstadisticasService(JdbcClient jdbc, AppProperties properties) {
        this.jdbc = jdbc;
        this.zona = properties.zonaHoraria().getId();
    }

    @Transactional(readOnly = true)
    public EstadisticasResponse calcular() {
        return new EstadisticasResponse(turnosPorEstado(), ingresosPorMes(), profesionalMasReservado());
    }

    private Map<String, Long> turnosPorEstado() {
        Map<String, Long> resultado = new LinkedHashMap<>();
        ESTADOS.forEach(e -> resultado.put(e, 0L));
        jdbc.sql("select estado, count(*) as cantidad from turnos group by estado")
                .query((rs, n) -> Map.entry(rs.getString("estado"), rs.getLong("cantidad")))
                .list()
                .forEach(e -> resultado.put(e.getKey(), e.getValue()));
        return resultado;
    }

    private List<IngresoMensual> ingresosPorMes() {
        return jdbc.sql("""
                        select to_char(inicio at time zone :zona, 'YYYY-MM') as mes,
                               count(*) as turnos, sum(precio) as ingresos
                        from turnos
                        where estado in ('RESERVADO', 'COMPLETADO')
                        group by mes
                        order by mes
                        """)
                .param("zona", zona)
                .query((rs, n) -> new IngresoMensual(rs.getString("mes"), rs.getLong("turnos"),
                        rs.getBigDecimal("ingresos"), "UYU"))
                .list();
    }

    private ProfesionalDestacado profesionalMasReservado() {
        return jdbc.sql("""
                        select p.id, p.nombre, count(*) as turnos
                        from turnos t join profesionales p on p.id = t.profesional_id
                        where t.estado <> 'CANCELADO'
                        group by p.id, p.nombre
                        order by turnos desc, p.nombre
                        limit 1
                        """)
                .query((rs, n) -> new ProfesionalDestacado(rs.getLong("id"), rs.getString("nombre"),
                        rs.getLong("turnos")))
                .optional()
                .orElse(null);
    }
}
