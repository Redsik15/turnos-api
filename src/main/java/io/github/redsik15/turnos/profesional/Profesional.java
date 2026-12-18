package io.github.redsik15.turnos.profesional;

import io.github.redsik15.turnos.auth.Usuario;
import io.github.redsik15.turnos.servicio.Servicio;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Barbero/peluquero que atiende turnos. Siempre está asociado a un usuario con rol PROFESIONAL. */
@Entity
@Table(name = "profesionales")
public class Profesional {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, unique = true)
    private Usuario usuario;

    @Column(nullable = false)
    private String nombre;

    private String bio;

    @Column(nullable = false)
    private boolean activo = true;

    @ManyToMany
    @JoinTable(name = "profesional_servicio",
            joinColumns = @JoinColumn(name = "profesional_id"),
            inverseJoinColumns = @JoinColumn(name = "servicio_id"))
    private Set<Servicio> servicios = new HashSet<>();

    protected Profesional() {
    }

    public Profesional(Usuario usuario, String nombre, String bio, Collection<Servicio> servicios) {
        this.usuario = usuario;
        this.nombre = nombre.trim();
        this.bio = bio;
        this.servicios.addAll(servicios);
    }

    public void actualizar(String nombre, String bio, Collection<Servicio> servicios, boolean activo) {
        this.nombre = nombre.trim();
        this.bio = bio;
        this.servicios.clear();
        this.servicios.addAll(servicios);
        this.activo = activo;
    }

    public boolean ofrece(Servicio servicio) {
        return servicios.stream().anyMatch(s -> s.getId().equals(servicio.getId()));
    }

    public boolean perteneceA(Long usuarioId) {
        return usuario.getId().equals(usuarioId);
    }

    public void desactivar() {
        this.activo = false;
    }

    public Long getId() {
        return id;
    }

    public Usuario getUsuario() {
        return usuario;
    }

    public String getNombre() {
        return nombre;
    }

    public String getBio() {
        return bio;
    }

    public boolean isActivo() {
        return activo;
    }

    public List<Servicio> getServiciosOrdenados() {
        return servicios.stream().sorted(Comparator.comparing(Servicio::getNombre)).toList();
    }
}
