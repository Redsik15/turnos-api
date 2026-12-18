package io.github.redsik15.turnos.turno;

import io.github.redsik15.turnos.auth.Usuario;
import io.github.redsik15.turnos.common.error.ConflictoException;
import io.github.redsik15.turnos.common.error.ReglaNegocioException;
import io.github.redsik15.turnos.profesional.Profesional;
import io.github.redsik15.turnos.servicio.Servicio;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Turno reservado por un cliente con un profesional para un servicio.
 * <p>
 * Las transiciones de estado viven acá (y no en el servicio) para que las reglas sean
 * testeables sin Spring y no se puedan saltear desde otro lugar del código.
 */
@Entity
@Table(name = "turnos")
public class Turno {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Usuario cliente;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profesional_id", nullable = false)
    private Profesional profesional;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "servicio_id", nullable = false)
    private Servicio servicio;

    @Column(nullable = false)
    private Instant inicio;

    @Column(nullable = false)
    private Instant fin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoTurno estado;

    /** Precio del servicio al momento de reservar: si después cambia, el turno conserva el suyo. */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal precio;

    private String notas;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Turno() {
    }

    public Turno(Usuario cliente, Profesional profesional, Servicio servicio, Instant inicio, Instant fin,
            String notas) {
        if (!inicio.isBefore(fin)) {
            throw new IllegalArgumentException("inicio debe ser anterior a fin");
        }
        this.cliente = cliente;
        this.profesional = profesional;
        this.servicio = servicio;
        this.inicio = inicio;
        this.fin = fin;
        this.precio = servicio.getPrecio();
        this.notas = notas;
        this.estado = EstadoTurno.RESERVADO;
    }

    /**
     * Cancela el turno.
     *
     * @param ahora              momento actual
     * @param ventanaCancelacion anticipación mínima exigida al cliente (ej: 2 h)
     * @param porStaff           true si cancela el profesional o un admin: no aplica la ventana
     */
    public void cancelar(Instant ahora, Duration ventanaCancelacion, boolean porStaff) {
        exigirReservado();
        if (!porStaff && ahora.plus(ventanaCancelacion).isAfter(inicio)) {
            throw new ReglaNegocioException("Los turnos se pueden cancelar hasta %s antes del inicio"
                    .formatted(formatear(ventanaCancelacion)));
        }
        this.estado = EstadoTurno.CANCELADO;
    }

    /** Registra el resultado de la atención: solo COMPLETADO o AUSENTE, y solo una vez empezado el turno. */
    public void registrarAsistencia(EstadoTurno nuevoEstado, Instant ahora) {
        if (nuevoEstado != EstadoTurno.COMPLETADO && nuevoEstado != EstadoTurno.AUSENTE) {
            throw new ReglaNegocioException("Solo se puede marcar un turno como COMPLETADO o AUSENTE");
        }
        exigirReservado();
        if (ahora.isBefore(inicio)) {
            throw new ReglaNegocioException("No se puede marcar un turno que todavía no empezó");
        }
        this.estado = nuevoEstado;
    }

    private void exigirReservado() {
        if (estado != EstadoTurno.RESERVADO) {
            throw new ConflictoException("El turno ya está " + estado);
        }
    }

    private static String formatear(Duration duracion) {
        long minutos = duracion.toMinutes();
        return minutos % 60 == 0 ? (minutos / 60) + " h" : minutos + " min";
    }

    public boolean esDelCliente(Long usuarioId) {
        return cliente.getId().equals(usuarioId);
    }

    public boolean esDelProfesional(Long usuarioId) {
        return profesional.perteneceA(usuarioId);
    }

    public Long getId() {
        return id;
    }

    public Usuario getCliente() {
        return cliente;
    }

    public Profesional getProfesional() {
        return profesional;
    }

    public Servicio getServicio() {
        return servicio;
    }

    public Instant getInicio() {
        return inicio;
    }

    public Instant getFin() {
        return fin;
    }

    public EstadoTurno getEstado() {
        return estado;
    }

    public BigDecimal getPrecio() {
        return precio;
    }

    public String getNotas() {
        return notas;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
