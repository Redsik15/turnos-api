package io.github.redsik15.turnos.turno;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface TurnoRepository extends JpaRepository<Turno, Long>, JpaSpecificationExecutor<Turno> {

    @EntityGraph(attributePaths = {"cliente", "profesional", "servicio"})
    Optional<Turno> findDetalladoById(Long id);

    @EntityGraph(attributePaths = {"cliente", "profesional", "servicio"})
    Page<Turno> findByClienteId(Long clienteId, Pageable pageable);

    @EntityGraph(attributePaths = {"cliente", "profesional", "servicio"})
    Page<Turno> findByClienteIdAndEstado(Long clienteId, EstadoTurno estado, Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"cliente", "profesional", "servicio"})
    Page<Turno> findAll(Specification<Turno> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"cliente", "profesional", "servicio"})
    @Query("""
            select t from Turno t
            where t.profesional.id = :profesionalId and t.inicio >= :desde and t.inicio < :hasta
            order by t.inicio
            """)
    List<Turno> agenda(Long profesionalId, Instant desde, Instant hasta);

    @Query("""
            select count(t) > 0 from Turno t
            where t.cliente.id = :clienteId and t.estado <> io.github.redsik15.turnos.turno.EstadoTurno.CANCELADO
              and t.inicio < :fin and t.fin > :inicio
            """)
    boolean clienteTieneTurnoSuperpuesto(Long clienteId, Instant inicio, Instant fin);
}
