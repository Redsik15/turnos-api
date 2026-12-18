package io.github.redsik15.turnos.turno;

import java.time.Instant;
import org.springframework.data.jpa.domain.Specification;

/** Filtros combinables para el listado de turnos del admin. Un filtro null no restringe. */
final class TurnoSpecifications {

    private TurnoSpecifications() {
    }

    static Specification<Turno> conEstado(EstadoTurno estado) {
        return (root, query, cb) -> estado == null ? null : cb.equal(root.get("estado"), estado);
    }

    static Specification<Turno> delProfesional(Long profesionalId) {
        return (root, query, cb) -> profesionalId == null ? null
                : cb.equal(root.get("profesional").get("id"), profesionalId);
    }

    static Specification<Turno> delCliente(Long clienteId) {
        return (root, query, cb) -> clienteId == null ? null : cb.equal(root.get("cliente").get("id"), clienteId);
    }

    static Specification<Turno> desde(Instant desde) {
        return (root, query, cb) -> desde == null ? null : cb.greaterThanOrEqualTo(root.get("inicio"), desde);
    }

    static Specification<Turno> hasta(Instant hasta) {
        return (root, query, cb) -> hasta == null ? null : cb.lessThan(root.get("inicio"), hasta);
    }
}
