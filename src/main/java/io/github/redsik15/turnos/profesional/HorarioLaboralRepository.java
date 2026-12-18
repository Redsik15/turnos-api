package io.github.redsik15.turnos.profesional;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface HorarioLaboralRepository extends JpaRepository<HorarioLaboral, Long> {

    List<HorarioLaboral> findByProfesionalIdOrderByDiaSemanaAscHoraInicioAsc(Long profesionalId);

    List<HorarioLaboral> findByProfesionalIdAndDiaSemanaOrderByHoraInicioAsc(Long profesionalId, DiaSemana diaSemana);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from HorarioLaboral h where h.profesional.id = :profesionalId")
    void borrarDeProfesional(Long profesionalId);
}
