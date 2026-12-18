package io.github.redsik15.turnos.profesional;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProfesionalRepository extends JpaRepository<Profesional, Long> {

    @EntityGraph(attributePaths = "servicios")
    @Query("""
            select distinct p from Profesional p
            where (:incluirInactivos = true or p.activo = true)
              and (:servicioId is null or exists (
                    select 1 from Profesional p2 join p2.servicios s where p2 = p and s.id = :servicioId))
            order by p.nombre
            """)
    List<Profesional> buscar(@Param("incluirInactivos") boolean incluirInactivos, @Param("servicioId") Long servicioId);

    @EntityGraph(attributePaths = "servicios")
    Optional<Profesional> findWithServiciosById(Long id);

    @EntityGraph(attributePaths = "servicios")
    Optional<Profesional> findByUsuarioId(Long usuarioId);
}
