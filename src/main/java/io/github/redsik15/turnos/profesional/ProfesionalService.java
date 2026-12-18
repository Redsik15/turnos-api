package io.github.redsik15.turnos.profesional;

import io.github.redsik15.turnos.auth.AuthService;
import io.github.redsik15.turnos.auth.Rol;
import io.github.redsik15.turnos.auth.Usuario;
import io.github.redsik15.turnos.auth.UsuarioActual;
import io.github.redsik15.turnos.common.config.AppProperties;
import io.github.redsik15.turnos.common.error.ConflictoException;
import io.github.redsik15.turnos.common.error.OperacionNoPermitidaException;
import io.github.redsik15.turnos.common.error.RecursoNoEncontradoException;
import io.github.redsik15.turnos.common.error.ReglaNegocioException;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.ActualizarProfesionalRequest;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.BloqueoRequest;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.BloqueoResponse;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.CrearProfesionalRequest;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.HorarioDto;
import io.github.redsik15.turnos.profesional.ProfesionalDtos.ProfesionalResponse;
import io.github.redsik15.turnos.servicio.Servicio;
import io.github.redsik15.turnos.servicio.ServicioRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfesionalService {

    private final ProfesionalRepository profesionales;
    private final HorarioLaboralRepository horarios;
    private final BloqueoRepository bloqueos;
    private final ServicioRepository servicios;
    private final AuthService authService;
    private final Clock clock;
    private final ZoneId zona;

    public ProfesionalService(ProfesionalRepository profesionales, HorarioLaboralRepository horarios,
            BloqueoRepository bloqueos, ServicioRepository servicios, AuthService authService, Clock clock,
            AppProperties properties) {
        this.profesionales = profesionales;
        this.horarios = horarios;
        this.bloqueos = bloqueos;
        this.servicios = servicios;
        this.authService = authService;
        this.clock = clock;
        this.zona = properties.zonaHoraria();
    }

    // ---------- Profesionales ----------

    @Transactional(readOnly = true)
    public List<ProfesionalResponse> listar(Long servicioId, boolean incluirInactivos) {
        return profesionales.buscar(incluirInactivos, servicioId).stream().map(ProfesionalResponse::de).toList();
    }

    @Transactional(readOnly = true)
    public ProfesionalResponse obtener(Long id) {
        return ProfesionalResponse.de(profesionales.findWithServiciosById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Profesional", id)));
    }

    @Transactional(readOnly = true)
    public ProfesionalResponse obtenerPorUsuario(Long usuarioId) {
        return ProfesionalResponse.de(buscarPorUsuario(usuarioId));
    }

    @Transactional
    public ProfesionalResponse crear(CrearProfesionalRequest request) {
        List<Servicio> ofrecidos = buscarServicios(request.servicioIds());
        Usuario usuario = authService.crearUsuario(request.email(), request.password(), request.nombre(),
                Rol.PROFESIONAL);
        Profesional profesional = new Profesional(usuario, request.nombre(), request.bio(), ofrecidos);
        return ProfesionalResponse.de(profesionales.save(profesional));
    }

    @Transactional
    public ProfesionalResponse actualizar(Long id, ActualizarProfesionalRequest request) {
        Profesional profesional = buscar(id);
        profesional.actualizar(request.nombre(), request.bio(), buscarServicios(request.servicioIds()),
                request.activo());
        return ProfesionalResponse.de(profesional);
    }

    @Transactional
    public void desactivar(Long id) {
        buscar(id).desactivar();
    }

    // ---------- Horarios ----------

    @Transactional(readOnly = true)
    public List<HorarioDto> horarios(Long profesionalId) {
        buscar(profesionalId);
        return horarios.findByProfesionalIdOrderByDiaSemanaAscHoraInicioAsc(profesionalId).stream()
                .map(HorarioDto::de)
                .sorted(Comparator.comparing(HorarioDto::diaSemana).thenComparing(HorarioDto::horaInicio))
                .toList();
    }

    /** Reemplaza la agenda semanal completa. Valida que no haya bloques superpuestos en un mismo día. */
    @Transactional
    public List<HorarioDto> reemplazarHorarios(Long profesionalId, List<HorarioDto> nuevos, UsuarioActual actor) {
        Profesional profesional = buscarGestionable(profesionalId, actor);
        validarSinSuperposicion(nuevos);
        horarios.borrarDeProfesional(profesionalId);
        horarios.saveAll(nuevos.stream()
                .map(h -> new HorarioLaboral(profesional, h.diaSemana(), h.horaInicio(), h.horaFin()))
                .toList());
        return horarios(profesionalId);
    }

    static void validarSinSuperposicion(List<HorarioDto> bloques) {
        Map<DiaSemana, List<HorarioDto>> porDia = bloques.stream()
                .collect(Collectors.groupingBy(HorarioDto::diaSemana));
        porDia.forEach((dia, delDia) -> {
            List<HorarioDto> ordenados = new ArrayList<>(delDia);
            ordenados.sort(Comparator.comparing(HorarioDto::horaInicio));
            for (int i = 1; i < ordenados.size(); i++) {
                if (ordenados.get(i).horaInicio().isBefore(ordenados.get(i - 1).horaFin())) {
                    throw new ReglaNegocioException("Hay bloques horarios superpuestos el día " + dia);
                }
            }
        });
    }

    // ---------- Bloqueos ----------

    @Transactional(readOnly = true)
    public List<BloqueoResponse> bloqueosVigentes(Long profesionalId) {
        buscar(profesionalId);
        return bloqueos.findByProfesionalIdAndHastaAfterOrderByDesdeAsc(profesionalId, clock.instant()).stream()
                .map(this::aResponse)
                .toList();
    }

    @Transactional
    public BloqueoResponse crearBloqueo(Long profesionalId, BloqueoRequest request, UsuarioActual actor) {
        Profesional profesional = buscarGestionable(profesionalId, actor);
        Instant desde = request.desde().atZone(zona).toInstant();
        Instant hasta = request.hasta().atZone(zona).toInstant();
        long afectados = bloqueos.contarTurnosReservadosEnIntervalo(profesionalId, desde, hasta);
        if (afectados > 0) {
            throw new ConflictoException("Hay %d turno(s) reservado(s) en ese período: cancelalos antes de bloquearlo"
                    .formatted(afectados));
        }
        return aResponse(bloqueos.save(new Bloqueo(profesional, desde, hasta, request.motivo())));
    }

    @Transactional
    public void eliminarBloqueo(Long profesionalId, Long bloqueoId, UsuarioActual actor) {
        buscarGestionable(profesionalId, actor);
        Bloqueo bloqueo = bloqueos.findById(bloqueoId)
                .filter(b -> b.getProfesional().getId().equals(profesionalId))
                .orElseThrow(() -> new RecursoNoEncontradoException("Bloqueo", bloqueoId));
        bloqueos.delete(bloqueo);
    }

    // ---------- Helpers compartidos con otros módulos ----------

    @Transactional(readOnly = true)
    public Profesional buscar(Long id) {
        return profesionales.findById(id).orElseThrow(() -> new RecursoNoEncontradoException("Profesional", id));
    }

    @Transactional(readOnly = true)
    public Profesional buscarPorUsuario(Long usuarioId) {
        return profesionales.findByUsuarioId(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Profesional del usuario", usuarioId));
    }

    /** Un admin gestiona a cualquiera; un profesional solo su propia agenda. */
    private Profesional buscarGestionable(Long profesionalId, UsuarioActual actor) {
        Profesional profesional = buscar(profesionalId);
        if (!actor.esAdmin() && !profesional.perteneceA(actor.id())) {
            throw new OperacionNoPermitidaException("Solo podés gestionar tu propia agenda");
        }
        return profesional;
    }

    private List<Servicio> buscarServicios(Set<Long> ids) {
        List<Servicio> encontrados = servicios.findAllById(ids);
        if (encontrados.size() != ids.size()) {
            throw new RecursoNoEncontradoException("Alguno de los servicios", ids);
        }
        return encontrados;
    }

    private BloqueoResponse aResponse(Bloqueo b) {
        return new BloqueoResponse(b.getId(), b.getDesde().atZone(zona).toOffsetDateTime(),
                b.getHasta().atZone(zona).toOffsetDateTime(), b.getMotivo());
    }
}
