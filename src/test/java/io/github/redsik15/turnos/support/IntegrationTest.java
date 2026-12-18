package io.github.redsik15.turnos.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.redsik15.turnos.auth.AuthService;
import io.github.redsik15.turnos.auth.Rol;
import io.github.redsik15.turnos.auth.Usuario;
import io.github.redsik15.turnos.profesional.DiaSemana;
import io.github.redsik15.turnos.profesional.HorarioLaboral;
import io.github.redsik15.turnos.profesional.HorarioLaboralRepository;
import io.github.redsik15.turnos.profesional.Profesional;
import io.github.redsik15.turnos.profesional.ProfesionalRepository;
import io.github.redsik15.turnos.servicio.Servicio;
import io.github.redsik15.turnos.servicio.ServicioRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base de los tests de integración: levanta la app completa contra PostgreSQL en Testcontainers,
 * limpia la base antes de cada test y fija el reloj en el lunes 4/3/2030 a las 09:00 (Montevideo).
 * Todos los tests comparten el mismo contexto de Spring (y el mismo contenedor) gracias al cache de contextos.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTest {

    protected static final ZoneId ZONA = ZoneId.of("America/Montevideo");
    protected static final LocalDate LUNES = LocalDate.of(2030, 3, 4);
    protected static final LocalDateTime AHORA = LUNES.atTime(9, 0);
    protected static final String ADMIN_EMAIL = "admin@test.uy";
    protected static final String ADMIN_PASSWORD = "admin-test-123";

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JsonMapper json;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected TestClock clock;

    @Autowired
    protected AuthService authService;

    @Autowired
    protected ServicioRepository servicioRepository;

    @Autowired
    protected ProfesionalRepository profesionalRepository;

    @Autowired
    protected HorarioLaboralRepository horarioRepository;

    @BeforeEach
    void limpiarBaseYFijarReloj() {
        jdbc.execute("""
                TRUNCATE turnos, bloqueos, horarios_laborales, profesional_servicio, profesionales, servicios
                RESTART IDENTITY CASCADE
                """);
        jdbc.update("DELETE FROM usuarios WHERE rol <> 'ADMIN'");
        clock.fijar(AHORA);
    }

    // ---------- Autenticación ----------

    protected String login(String email, String password) throws Exception {
        String respuesta = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(respuesta).get("accessToken").asString();
    }

    protected String tokenAdmin() throws Exception {
        return login(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    protected String nuevoCliente(String nombre) throws Exception {
        String email = nombre.toLowerCase().replace(' ', '.') + "@test.uy";
        authService.crearUsuario(email, "password123", nombre, Rol.CLIENTE);
        return login(email, "password123");
    }

    protected static MockHttpServletRequestBuilder conToken(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    // ---------- Datos de prueba ----------

    protected Servicio servicio(String nombre, int minutos, String precio) {
        return servicioRepository.save(new Servicio(nombre, null, minutos, new BigDecimal(precio)));
    }

    /** Profesional que atiende de lunes a viernes de 09 a 13 y de 14 a 19. */
    protected ProfesionalDePrueba profesional(String nombre, Servicio... servicios) throws Exception {
        String email = nombre.toLowerCase().replace(' ', '.') + "@pro.test.uy";
        Usuario usuario = authService.crearUsuario(email, "password123", nombre, Rol.PROFESIONAL);
        Profesional profesional = profesionalRepository.save(new Profesional(usuario, nombre, null, List.of(servicios)));
        List<HorarioLaboral> horarios = new ArrayList<>();
        for (DiaSemana dia : List.of(DiaSemana.LUNES, DiaSemana.MARTES, DiaSemana.MIERCOLES, DiaSemana.JUEVES,
                DiaSemana.VIERNES)) {
            horarios.add(new HorarioLaboral(profesional, dia, LocalTime.of(9, 0), LocalTime.of(13, 0)));
            horarios.add(new HorarioLaboral(profesional, dia, LocalTime.of(14, 0), LocalTime.of(19, 0)));
        }
        horarioRepository.saveAll(horarios);
        return new ProfesionalDePrueba(profesional.getId(), login(email, "password123"));
    }

    protected record ProfesionalDePrueba(Long id, String token) {
    }

    // ---------- Turnos ----------

    protected ResultActions reservar(String token, Long profesionalId, Long servicioId, LocalDateTime inicio)
            throws Exception {
        return mvc.perform(conToken(post("/api/v1/turnos"), token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(aJson(Map.of(
                        "profesionalId", profesionalId,
                        "servicioId", servicioId,
                        "inicio", inicio.toString()))));
    }

    protected Long reservarOk(String token, Long profesionalId, Long servicioId, LocalDateTime inicio)
            throws Exception {
        String respuesta = reservar(token, profesionalId, servicioId, inicio)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return leer(respuesta).get("id").asLong();
    }

    // ---------- JSON ----------

    protected String aJson(Object valor) {
        return json.writeValueAsString(valor);
    }

    protected JsonNode leer(String contenido) {
        return json.readTree(contenido);
    }
}
