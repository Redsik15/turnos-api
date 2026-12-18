package io.github.redsik15.turnos.demo;

import io.github.redsik15.turnos.auth.AuthService;
import io.github.redsik15.turnos.auth.Rol;
import io.github.redsik15.turnos.auth.Usuario;
import io.github.redsik15.turnos.common.config.AppProperties;
import io.github.redsik15.turnos.profesional.Bloqueo;
import io.github.redsik15.turnos.profesional.BloqueoRepository;
import io.github.redsik15.turnos.profesional.DiaSemana;
import io.github.redsik15.turnos.profesional.HorarioLaboral;
import io.github.redsik15.turnos.profesional.HorarioLaboralRepository;
import io.github.redsik15.turnos.profesional.Profesional;
import io.github.redsik15.turnos.profesional.ProfesionalRepository;
import io.github.redsik15.turnos.servicio.Servicio;
import io.github.redsik15.turnos.servicio.ServicioRepository;
import io.github.redsik15.turnos.turno.EstadoTurno;
import io.github.redsik15.turnos.turno.Turno;
import io.github.redsik15.turnos.turno.TurnoRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Datos de ejemplo para probar la API apenas se levanta (perfil {@code demo}).
 * Es idempotente: si ya hay servicios cargados, no hace nada.
 */
@Component
@Profile("demo")
@Order(1)
public class DemoDataLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataLoader.class);

    private final AuthService authService;
    private final ServicioRepository servicios;
    private final ProfesionalRepository profesionales;
    private final HorarioLaboralRepository horarios;
    private final BloqueoRepository bloqueos;
    private final TurnoRepository turnos;
    private final Clock clock;
    private final ZoneId zona;

    public DemoDataLoader(AuthService authService, ServicioRepository servicios, ProfesionalRepository profesionales,
            HorarioLaboralRepository horarios, BloqueoRepository bloqueos, TurnoRepository turnos, Clock clock,
            AppProperties properties) {
        this.authService = authService;
        this.servicios = servicios;
        this.profesionales = profesionales;
        this.horarios = horarios;
        this.bloqueos = bloqueos;
        this.turnos = turnos;
        this.clock = clock;
        this.zona = properties.zonaHoraria();
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (servicios.count() > 0) {
            log.info("Datos demo ya cargados, se omite la carga");
            return;
        }
        Servicio corte = servicios.save(new Servicio("Corte clásico", "Corte a tijera y máquina, lavado incluido", 30, new BigDecimal("550.00")));
        Servicio corteBarba = servicios.save(new Servicio("Corte + barba", "Corte completo y perfilado de barba con navaja", 45, new BigDecimal("800.00")));
        Servicio barba = servicios.save(new Servicio("Perfilado de barba", "Perfilado con navaja y toalla caliente", 20, new BigDecimal("350.00")));
        Servicio infantil = servicios.save(new Servicio("Corte infantil", "Para menores de 12 años", 30, new BigDecimal("450.00")));
        Servicio color = servicios.save(new Servicio("Color / mechas", "Coloración completa o mechas", 90, new BigDecimal("1600.00")));

        Usuario usuarioNico = authService.crearUsuario("nico@turnos.local", "profesional123", "Nico Rodríguez", Rol.PROFESIONAL);
        Profesional nico = profesionales.save(new Profesional(usuarioNico, "Nico Rodríguez",
                "Barbero hace 8 años. Especialista en fades y barba clásica.", List.of(corte, corteBarba, barba, infantil)));
        Usuario usuarioSofi = authService.crearUsuario("sofi@turnos.local", "profesional123", "Sofía Méndez", Rol.PROFESIONAL);
        Profesional sofi = profesionales.save(new Profesional(usuarioSofi, "Sofía Méndez",
                "Estilista y colorista.", List.of(corte, color, infantil)));

        List<HorarioLaboral> agenda = new ArrayList<>();
        for (DiaSemana dia : List.of(DiaSemana.LUNES, DiaSemana.MARTES, DiaSemana.MIERCOLES, DiaSemana.JUEVES, DiaSemana.VIERNES)) {
            agenda.add(new HorarioLaboral(nico, dia, LocalTime.of(9, 0), LocalTime.of(13, 0)));
            agenda.add(new HorarioLaboral(nico, dia, LocalTime.of(14, 0), LocalTime.of(19, 0)));
        }
        agenda.add(new HorarioLaboral(nico, DiaSemana.SABADO, LocalTime.of(9, 0), LocalTime.of(14, 0)));
        for (DiaSemana dia : List.of(DiaSemana.MARTES, DiaSemana.MIERCOLES, DiaSemana.JUEVES, DiaSemana.VIERNES, DiaSemana.SABADO)) {
            agenda.add(new HorarioLaboral(sofi, dia, LocalTime.of(10, 0), LocalTime.of(18, 0)));
        }
        horarios.saveAll(agenda);

        Usuario lucia = authService.crearUsuario("cliente@turnos.local", "cliente123", "Lucía Fernández", Rol.CLIENTE);
        Usuario diego = authService.crearUsuario("diego@turnos.local", "cliente123", "Diego Silva", Rol.CLIENTE);

        LocalDate hoy = LocalDate.now(clock.withZone(zona));
        // Historial: turnos de la semana pasada ya atendidos (alimentan las estadísticas).
        LocalDate lunesPasado = hoy.minusWeeks(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        historico(lucia, nico, corteBarba, lunesPasado.atTime(10, 0), EstadoTurno.COMPLETADO);
        historico(diego, nico, corte, lunesPasado.atTime(11, 0), EstadoTurno.COMPLETADO);
        historico(diego, sofi, color, lunesPasado.plusDays(1).atTime(15, 0), EstadoTurno.AUSENTE);
        historico(lucia, sofi, corte, lunesPasado.plusDays(3).atTime(10, 0), EstadoTurno.COMPLETADO);

        // Próximos turnos: el próximo martes (siempre en el futuro, ambos atienden).
        LocalDate proximoMartes = hoy.with(TemporalAdjusters.next(DayOfWeek.TUESDAY));
        futuro(lucia, nico, corte, proximoMartes.atTime(10, 0));
        futuro(diego, nico, barba, proximoMartes.atTime(11, 0));
        futuro(diego, sofi, corte, proximoMartes.atTime(16, 0));

        // Sofía no atiende el sábado siguiente (capacitación).
        LocalDate sabado = proximoMartes.with(TemporalAdjusters.next(DayOfWeek.SATURDAY));
        bloqueos.save(new Bloqueo(sofi, sabado.atStartOfDay(zona).toInstant(),
                sabado.plusDays(1).atStartOfDay(zona).toInstant(), "Capacitación"));

        log.info("Datos demo cargados: 5 servicios, 2 profesionales, 2 clientes, 7 turnos");
    }

    private void historico(Usuario cliente, Profesional profesional, Servicio servicio, LocalDateTime inicio,
            EstadoTurno resultado) {
        Turno turno = futuro(cliente, profesional, servicio, inicio);
        turno.registrarAsistencia(resultado, clock.instant());
    }

    private Turno futuro(Usuario cliente, Profesional profesional, Servicio servicio, LocalDateTime inicio) {
        return turnos.save(new Turno(cliente, profesional, servicio, inicio.atZone(zona).toInstant(),
                inicio.plus(servicio.duracion()).atZone(zona).toInstant(), null));
    }
}
