package io.github.redsik15.turnos.profesional;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BloqueoRepository extends JpaRepository<Bloqueo, Long> {

    List<Bloqueo> findByProfesionalIdAndHastaAfterOrderByDesdeAsc(Long profesionalId, Instant desde);

    /** Bloqueos que se superponen con el intervalo [desde, hasta). */
    @Query("""
            select b from Bloqueo b
            where b.profesional.id = :profesionalId and b.desde < :hasta and b.hasta > :desde
            order by b.desde
            """)
    List<Bloqueo> enIntervalo(Long profesionalId, Instant desde, Instant hasta);

    /**
     * Cuenta turnos todavía reservados dentro del intervalo. Es SQL nativo a propósito: así el módulo
     * de profesionales no depende de las clases del módulo de turnos (que sí depende de este).
     */
    @Query(value = """
            select count(*) from turnos t
            where t.profesional_id = :profesionalId and t.estado = 'RESERVADO'
              and t.inicio < :hasta and t.fin > :desde
            """, nativeQuery = true)
    long contarTurnosReservadosEnIntervalo(Long profesionalId, Instant desde, Instant hasta);
}
