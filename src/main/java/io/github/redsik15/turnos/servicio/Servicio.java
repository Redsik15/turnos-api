package io.github.redsik15.turnos.servicio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Duration;

/** Un servicio que ofrece la barbería (corte, barba, color...). */
@Entity
@Table(name = "servicios")
public class Servicio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String nombre;

    private String descripcion;

    @Column(name = "duracion_minutos", nullable = false)
    private int duracionMinutos;

    /** Precio en pesos uruguayos (UYU). */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal precio;

    @Column(nullable = false)
    private boolean activo = true;

    protected Servicio() {
    }

    public Servicio(String nombre, String descripcion, int duracionMinutos, BigDecimal precio) {
        actualizar(nombre, descripcion, duracionMinutos, precio, true);
    }

    public final void actualizar(String nombre, String descripcion, int duracionMinutos, BigDecimal precio,
            boolean activo) {
        this.nombre = nombre.trim();
        this.descripcion = descripcion;
        this.duracionMinutos = duracionMinutos;
        this.precio = precio;
        this.activo = activo;
    }

    public Duration duracion() {
        return Duration.ofMinutes(duracionMinutos);
    }

    public void desactivar() {
        this.activo = false;
    }

    public Long getId() {
        return id;
    }

    public String getNombre() {
        return nombre;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public int getDuracionMinutos() {
        return duracionMinutos;
    }

    public BigDecimal getPrecio() {
        return precio;
    }

    public boolean isActivo() {
        return activo;
    }
}
