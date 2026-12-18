package io.github.redsik15.turnos.profesional;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/** Período en el que el profesional no atiende (vacaciones, feriado, trámite...). */
@Entity
@Table(name = "bloqueos")
public class Bloqueo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profesional_id", nullable = false)
    private Profesional profesional;

    @Column(nullable = false)
    private Instant desde;

    @Column(nullable = false)
    private Instant hasta;

    @Column(nullable = false)
    private String motivo;

    protected Bloqueo() {
    }

    public Bloqueo(Profesional profesional, Instant desde, Instant hasta, String motivo) {
        this.profesional = profesional;
        this.desde = desde;
        this.hasta = hasta;
        this.motivo = motivo.trim();
    }

    public Long getId() {
        return id;
    }

    public Profesional getProfesional() {
        return profesional;
    }

    public Instant getDesde() {
        return desde;
    }

    public Instant getHasta() {
        return hasta;
    }

    public String getMotivo() {
        return motivo;
    }
}
