package io.github.redsik15.turnos.disponibilidad;

import io.github.redsik15.turnos.common.config.AppProperties;
import io.github.redsik15.turnos.common.error.ConflictoException;
import io.github.redsik15.turnos.common.error.ReglaNegocioException;
import io.github.redsik15.turnos.common.metricas.MetricasTurnos;
import io.github.redsik15.turnos.common.metricas.MetricasTurnos.MotivoRechazo;
import io.github.redsik15.turnos.disponibilidad.CalculadoraDisponibilidad.BloqueHorario;
import io.github.redsik15.turnos.disponibilidad.CalculadoraDisponibilidad.Resultado;
import io.github.redsik15.turnos.profesional.BloqueoRepository;
import io.github.redsik15.turnos.profesional.DiaSemana;
import io.github.redsik15.turnos.profesional.HorarioLaboralRepository;
import io.github.redsik15.turnos.profesional.Profesional;
import io.github.redsik15.turnos.profesional.ProfesionalService;
import io.github.redsik15.turnos.servicio.Servicio;
import io.github.redsik15.turnos.servicio.ServicioService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Orquesta la consulta de disponibilidad: junta horarios, bloqueos y turnos ocupados de la base
 * y delega la decisión en {@link CalculadoraDisponibilidad}.
 */
@Service
public class DisponibilidadService {

    private final ProfesionalService profesionalService;
    private final ServicioService servicioService;
    private final HorarioLaboralRepository horarios;
    private final BloqueoRepository bloqueos;
    private final OcupacionRepository ocupacion;
    private final CalculadoraDisponibilidad calculadora;
    private final MetricasTurnos metricas;
    private final Clock clock;
    private final ZoneId zona;

    public DisponibilidadService(ProfesionalService profesionalService, ServicioService servicioService,
            HorarioLaboralRepository horarios, BloqueoRepository bloqueos, OcupacionRepository ocupacion,
            MetricasTurnos metricas, Clock clock, AppProperties properties) {
        this.profesionalService = profesionalService;
        this.servicioService = servicioService;
        this.horarios = horarios;
        this.bloqueos = bloqueos;
        this.ocupacion = ocupacion;
        this.calculadora = new CalculadoraDisponibilidad(properties.reservas().granularidad());
        this.metricas = metricas;
        this.clock = clock;
        this.zona = properties.zonaHoraria();
    }

    @Transactional(readOnly = true)
    public DisponibilidadResponse consultar(Long profesionalId, LocalDate fecha, Long servicioId) {
        Profesional profesional = profesionalService.buscar(profesionalId);
        Servicio servicio = servicioService.buscar(servicioId);
        validarProfesionalYServicio(profesional, servicio);

        Intervalo dia = new Intervalo(fecha.atStartOfDay(), fecha.plusDays(1).atStartOfDay());
        List<Intervalo> slots = calculadora.slotsLibres(fecha, servicio.duracion(),
                bloquesDelDia(profesionalId, fecha), bloqueosEn(profesionalId, dia), ocupadosEn(profesionalId, dia),
                ahora());
        return new DisponibilidadResponse(profesionalId, servicioId, fecha, servicio.getDuracionMinutos(),
                zona.getId(), slots.stream()
                        .map(s -> new DisponibilidadResponse.Slot(s.inicio().atZone(zona).toOffsetDateTime(),
                                s.fin().atZone(zona).toOffsetDateTime()))
                        .toList());
    }

    /**
     * Verifica que un turno puntual sea reservable y devuelve su intervalo.
     * Lanza 422 si viola una regla de agenda y 409 si choca con otro turno del profesional.
     */
    @Transactional(readOnly = true)
    public Intervalo validarReserva(Profesional profesional, Servicio servicio, LocalDateTime inicio) {
        try {
            validarProfesionalYServicio(profesional, servicio);
        } catch (ReglaNegocioException e) {
            metricas.reservaRechazada(MotivoRechazo.PROFESIONAL_O_SERVICIO_NO_DISPONIBLE);
            throw e;
        }
        Intervalo turno = Intervalo.de(inicio, servicio.duracion());
        Resultado resultado = calculadora.validar(turno,
                bloquesDelDia(profesional.getId(), inicio.toLocalDate()),
                bloqueosEn(profesional.getId(), turno),
                ocupadosEn(profesional.getId(), turno),
                ahora());
        switch (resultado) {
            case OK -> {
                return turno;
            }
            case EN_EL_PASADO -> {
                metricas.reservaRechazada(MotivoRechazo.EN_EL_PASADO);
                throw new ReglaNegocioException("No se puede reservar un turno en el pasado");
            }
            case FUERA_DE_HORARIO -> {
                metricas.reservaRechazada(MotivoRechazo.FUERA_DE_HORARIO);
                throw new ReglaNegocioException("El turno no entra dentro del horario de atención del profesional");
            }
            case BLOQUEADO -> {
                metricas.reservaRechazada(MotivoRechazo.BLOQUEO_AGENDA);
                throw new ReglaNegocioException("El profesional no atiende en esa fecha (bloqueo de agenda)");
            }
            case SUPERPUESTO -> {
                metricas.reservaRechazada(MotivoRechazo.PROFESIONAL_OCUPADO);
                throw new ConflictoException("El profesional ya tiene un turno en ese horario");
            }
            default -> throw new IllegalStateException("Resultado no contemplado: " + resultado);
        }
    }

    private static void validarProfesionalYServicio(Profesional profesional, Servicio servicio) {
        if (!profesional.isActivo()) {
            throw new ReglaNegocioException("El profesional no está activo");
        }
        if (!servicio.isActivo()) {
            throw new ReglaNegocioException("El servicio no está activo");
        }
        if (!profesional.ofrece(servicio)) {
            throw new ReglaNegocioException("El profesional no ofrece ese servicio");
        }
    }

    private List<BloqueHorario> bloquesDelDia(Long profesionalId, LocalDate fecha) {
        return horarios.findByProfesionalIdAndDiaSemanaOrderByHoraInicioAsc(profesionalId,
                        DiaSemana.de(fecha.getDayOfWeek())).stream()
                .map(h -> new BloqueHorario(h.getHoraInicio(), h.getHoraFin()))
                .toList();
    }

    private List<Intervalo> bloqueosEn(Long profesionalId, Intervalo rango) {
        return bloqueos.enIntervalo(profesionalId, instante(rango.inicio()), instante(rango.fin())).stream()
                .map(b -> new Intervalo(local(b.getDesde()), local(b.getHasta())))
                .toList();
    }

    private List<Intervalo> ocupadosEn(Long profesionalId, Intervalo rango) {
        return ocupacion.ocupadosDelProfesional(profesionalId, instante(rango.inicio()), instante(rango.fin()))
                .stream()
                .map(o -> new Intervalo(local(o.inicio()), local(o.fin())))
                .toList();
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(clock.withZone(zona));
    }

    private Instant instante(LocalDateTime local) {
        return local.atZone(zona).toInstant();
    }

    private LocalDateTime local(Instant instante) {
        return LocalDateTime.ofInstant(instante, zona);
    }
}
