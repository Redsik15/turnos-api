package io.github.redsik15.turnos.turno;

import io.github.redsik15.turnos.auth.Usuario;
import io.github.redsik15.turnos.auth.UsuarioActual;
import io.github.redsik15.turnos.auth.UsuarioRepository;
import io.github.redsik15.turnos.common.config.AppProperties;
import io.github.redsik15.turnos.common.error.ConflictoException;
import io.github.redsik15.turnos.common.error.OperacionNoPermitidaException;
import io.github.redsik15.turnos.common.error.RecursoNoEncontradoException;
import io.github.redsik15.turnos.common.error.ReglaNegocioException;
import io.github.redsik15.turnos.common.metricas.MetricasTurnos;
import io.github.redsik15.turnos.common.metricas.MetricasTurnos.CanceladoPor;
import io.github.redsik15.turnos.common.metricas.MetricasTurnos.MotivoRechazo;
import io.github.redsik15.turnos.common.web.PaginaResponse;
import io.github.redsik15.turnos.disponibilidad.DisponibilidadService;
import io.github.redsik15.turnos.disponibilidad.Intervalo;
import io.github.redsik15.turnos.profesional.Profesional;
import io.github.redsik15.turnos.profesional.ProfesionalService;
import io.github.redsik15.turnos.servicio.Servicio;
import io.github.redsik15.turnos.servicio.ServicioService;
import io.github.redsik15.turnos.turno.TurnoDtos.ReservaRequest;
import io.github.redsik15.turnos.turno.TurnoDtos.TurnoResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TurnoService {

    private static final Logger log = LoggerFactory.getLogger(TurnoService.class);
    private static final int MAX_DIAS_AGENDA = 62;

    private final TurnoRepository turnos;
    private final UsuarioRepository usuarios;
    private final ProfesionalService profesionalService;
    private final ServicioService servicioService;
    private final DisponibilidadService disponibilidadService;
    private final TurnoMapper mapper;
    private final MetricasTurnos metricas;
    private final Clock clock;
    private final ZoneId zona;
    private final Duration ventanaCancelacion;

    public TurnoService(TurnoRepository turnos, UsuarioRepository usuarios, ProfesionalService profesionalService,
            ServicioService servicioService, DisponibilidadService disponibilidadService, TurnoMapper mapper,
            MetricasTurnos metricas, Clock clock, AppProperties properties) {
        this.turnos = turnos;
        this.usuarios = usuarios;
        this.profesionalService = profesionalService;
        this.servicioService = servicioService;
        this.disponibilidadService = disponibilidadService;
        this.mapper = mapper;
        this.metricas = metricas;
        this.clock = clock;
        this.zona = properties.zonaHoraria();
        this.ventanaCancelacion = properties.reservas().ventanaCancelacion();
    }

    /**
     * Reserva un turno. Las reglas se validan en la aplicación para dar mensajes claros, y la base
     * (EXCLUDE constraint) actúa como garantía final ante reservas concurrentes del mismo horario.
     */
    @Transactional
    public TurnoResponse reservar(UsuarioActual actor, ReservaRequest request) {
        Usuario cliente = usuarios.getReferenceById(actor.id());
        Profesional profesional = profesionalService.buscar(request.profesionalId());
        Servicio servicio = servicioService.buscar(request.servicioId());

        Intervalo intervalo = disponibilidadService.validarReserva(profesional, servicio, request.inicio());
        Instant inicio = intervalo.inicio().atZone(zona).toInstant();
        Instant fin = intervalo.fin().atZone(zona).toInstant();

        if (turnos.clienteTieneTurnoSuperpuesto(actor.id(), inicio, fin)) {
            metricas.reservaRechazada(MotivoRechazo.CLIENTE_SUPERPUESTO);
            throw new ConflictoException("Ya tenés otro turno que se superpone con ese horario");
        }
        // saveAndFlush: si la base rechaza el turno por el EXCLUDE constraint, queremos enterarnos acá.
        Turno turno;
        try {
            turno = turnos.saveAndFlush(new Turno(cliente, profesional, servicio, inicio, fin, request.notas()));
        } catch (DataIntegrityViolationException e) {
            metricas.reservaRechazada(MotivoRechazo.CONCURRENCIA);
            throw e; // GlobalExceptionHandler la traduce a 409
        }
        metricas.turnoReservado();
        log.info("Turno {} reservado: profesional={} servicio={} inicio={}", turno.getId(), profesional.getId(),
                servicio.getId(), intervalo.inicio());
        return mapper.aResponse(turno);
    }

    @Transactional(readOnly = true)
    public PaginaResponse<TurnoResponse> misTurnos(Long clienteId, EstadoTurno estado, Pageable pageable) {
        Page<Turno> pagina = estado == null
                ? turnos.findByClienteId(clienteId, pageable)
                : turnos.findByClienteIdAndEstado(clienteId, estado, pageable);
        return PaginaResponse.de(pagina, mapper::aResponse);
    }

    @Transactional(readOnly = true)
    public TurnoResponse obtener(Long id, UsuarioActual actor) {
        Turno turno = buscar(id);
        if (!actor.esAdmin() && !turno.esDelCliente(actor.id()) && !turno.esDelProfesional(actor.id())) {
            throw new OperacionNoPermitidaException("No podés ver un turno ajeno");
        }
        return mapper.aResponse(turno);
    }

    /**
     * El cliente puede cancelar su turno hasta la ventana configurada antes del inicio.
     * El profesional del turno y los admins pueden cancelar en cualquier momento.
     */
    @Transactional
    public TurnoResponse cancelar(Long id, UsuarioActual actor) {
        Turno turno = buscar(id);
        boolean esStaff = actor.esAdmin() || turno.esDelProfesional(actor.id());
        if (!esStaff && !turno.esDelCliente(actor.id())) {
            throw new OperacionNoPermitidaException("No podés cancelar un turno ajeno");
        }
        turno.cancelar(clock.instant(), ventanaCancelacion, esStaff);
        metricas.turnoCancelado(actor.esAdmin() ? CanceladoPor.ADMIN
                : turno.esDelProfesional(actor.id()) ? CanceladoPor.PROFESIONAL
                : CanceladoPor.CLIENTE);
        log.info("Turno {} cancelado por usuario {}", id, actor.id());
        return mapper.aResponse(turno);
    }

    @Transactional
    public TurnoResponse registrarAsistencia(Long id, EstadoTurno estado, UsuarioActual actor) {
        Turno turno = buscar(id);
        if (!actor.esAdmin() && !turno.esDelProfesional(actor.id())) {
            throw new OperacionNoPermitidaException("Solo el profesional del turno o un admin pueden cambiar su estado");
        }
        turno.registrarAsistencia(estado, clock.instant());
        log.info("Turno {} marcado como {} por usuario {}", id, estado, actor.id());
        return mapper.aResponse(turno);
    }

    @Transactional(readOnly = true)
    public List<TurnoResponse> agenda(UsuarioActual actor, LocalDate desde, LocalDate hasta) {
        LocalDate inicio = desde != null ? desde : LocalDate.now(clock.withZone(zona));
        LocalDate fin = hasta != null ? hasta : inicio.plusDays(7);
        if (fin.isBefore(inicio)) {
            throw new ReglaNegocioException("'hasta' no puede ser anterior a 'desde'");
        }
        if (fin.isAfter(inicio.plusDays(MAX_DIAS_AGENDA))) {
            throw new ReglaNegocioException("El rango máximo de agenda es de %d días".formatted(MAX_DIAS_AGENDA));
        }
        Profesional profesional = profesionalService.buscarPorUsuario(actor.id());
        return turnos.agenda(profesional.getId(), inicioDelDia(inicio), inicioDelDia(fin.plusDays(1))).stream()
                .map(mapper::aResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PaginaResponse<TurnoResponse> buscar(EstadoTurno estado, Long profesionalId, Long clienteId,
            LocalDate desde, LocalDate hasta, Pageable pageable) {
        Specification<Turno> filtro = Specification.allOf(
                TurnoSpecifications.conEstado(estado),
                TurnoSpecifications.delProfesional(profesionalId),
                TurnoSpecifications.delCliente(clienteId),
                TurnoSpecifications.desde(desde != null ? inicioDelDia(desde) : null),
                TurnoSpecifications.hasta(hasta != null ? inicioDelDia(hasta.plusDays(1)) : null));
        return PaginaResponse.de(turnos.findAll(filtro, pageable), mapper::aResponse);
    }

    private Turno buscar(Long id) {
        return turnos.findDetalladoById(id).orElseThrow(() -> new RecursoNoEncontradoException("Turno", id));
    }

    private Instant inicioDelDia(LocalDate fecha) {
        return fecha.atStartOfDay(zona).toInstant();
    }
}
