package io.github.redsik15.turnos.servicio;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.redsik15.turnos.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Servicios y profesionales: lectura pública, gestión restringida por rol. */
class CatalogoIntegrationTest extends IntegrationTest {

    private static final Map<String, Object> CORTE = Map.of(
            "nombre", "Corte clásico", "duracionMinutos", 30, "precio", 550);

    @Test
    void adminCreaModificaYDaDeBajaUnServicio() throws Exception {
        String admin = tokenAdmin();
        String respuesta = mvc.perform(conToken(post("/api/v1/servicios"), admin)
                        .contentType(MediaType.APPLICATION_JSON).content(aJson(CORTE)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.moneda").value("UYU"))
                .andExpect(jsonPath("$.activo").value(true))
                .andReturn().getResponse().getContentAsString();
        long id = leer(respuesta).get("id").asLong();

        mvc.perform(conToken(put("/api/v1/servicios/{id}", id), admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("nombre", "Corte clásico", "duracionMinutos", 40, "precio", 600))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.duracionMinutos").value(40));

        mvc.perform(conToken(delete("/api/v1/servicios/{id}", id), admin))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/servicios")).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/servicios").param("incluirInactivos", "true"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].activo").value(false));
    }

    @Test
    void serviciosSonPublicosParaLectura() throws Exception {
        servicio("Barba", 20, "350.00");

        mvc.perform(get("/api/v1/servicios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombre").value("Barba"))
                .andExpect(jsonPath("$[0].precio").value(350.00));
    }

    @Test
    void servicioInexistenteDevuelve404() throws Exception {
        mvc.perform(get("/api/v1/servicios/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RECURSO_NO_ENCONTRADO"));
    }

    @Test
    void servicioConNombreRepetidoDevuelve409() throws Exception {
        servicio("Corte clásico", 30, "550.00");

        mvc.perform(conToken(post("/api/v1/servicios"), tokenAdmin())
                        .contentType(MediaType.APPLICATION_JSON).content(aJson(CORTE)))
                .andExpect(status().isConflict());
    }

    @Test
    void clienteNoPuedeCrearServicios() throws Exception {
        mvc.perform(conToken(post("/api/v1/servicios"), nuevoCliente("Ana Gomez"))
                        .contentType(MediaType.APPLICATION_JSON).content(aJson(CORTE)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("PROHIBIDO"));
    }

    @Test
    void anonimoNoPuedeCrearServicios() throws Exception {
        mvc.perform(post("/api/v1/servicios").contentType(MediaType.APPLICATION_JSON).content(aJson(CORTE)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminDaDeAltaUnProfesionalQuePuedeLoguearse() throws Exception {
        Long corte = servicio("Corte", 30, "550.00").getId();
        Long barba = servicio("Barba", 20, "350.00").getId();

        mvc.perform(conToken(post("/api/v1/profesionales"), tokenAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("nombre", "Nico Rodríguez", "email", "nico@test.uy",
                                "password", "claveNico123", "servicioIds", List.of(corte, barba)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.servicios", hasSize(2)))
                .andExpect(jsonPath("$.servicios[0].nombre").value("Barba"));

        String token = login("nico@test.uy", "claveNico123");
        mvc.perform(conToken(get("/api/v1/profesionales/me"), token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Nico Rodríguez"));
        mvc.perform(get("/api/v1/profesionales").param("servicioId", barba.toString()))
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void altaDeProfesionalConServicioInexistenteDevuelve404() throws Exception {
        mvc.perform(conToken(post("/api/v1/profesionales"), tokenAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("nombre", "Nico", "email", "nico@test.uy",
                                "password", "claveNico123", "servicioIds", List.of(999)))))
                .andExpect(status().isNotFound());
    }

    @Test
    void profesionalDadoDeBajaNoApareceEnElListadoPublico() throws Exception {
        var corte = servicio("Corte", 30, "550.00");
        var nico = profesional("Nico", corte);
        profesional("Sofi", corte);

        mvc.perform(conToken(delete("/api/v1/profesionales/{id}", nico.id()), tokenAdmin()))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/profesionales"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].nombre").value("Sofi"));
    }

    @Test
    void profesionalGestionaSusHorariosConVariosBloquesPorDia() throws Exception {
        var nico = profesional("Nico", servicio("Corte", 30, "550.00"));

        mvc.perform(conToken(put("/api/v1/profesionales/{id}/horarios", nico.id()), nico.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("horarios", List.of(
                                Map.of("diaSemana", "SABADO", "horaInicio", "09:00", "horaFin", "13:00"),
                                Map.of("diaSemana", "MARTES", "horaInicio", "15:00", "horaFin", "20:00"),
                                Map.of("diaSemana", "MARTES", "horaInicio", "09:00", "horaFin", "12:00"))))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].diaSemana").value("MARTES"))
                .andExpect(jsonPath("$[0].horaInicio").value("09:00:00"))
                .andExpect(jsonPath("$[2].diaSemana").value("SABADO"));

        mvc.perform(get("/api/v1/profesionales/{id}/horarios", nico.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));
    }

    @Test
    void horariosSuperpuestosDevuelven422() throws Exception {
        var nico = profesional("Nico", servicio("Corte", 30, "550.00"));

        mvc.perform(conToken(put("/api/v1/profesionales/{id}/horarios", nico.id()), nico.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("horarios", List.of(
                                Map.of("diaSemana", "LUNES", "horaInicio", "09:00", "horaFin", "13:00"),
                                Map.of("diaSemana", "LUNES", "horaInicio", "12:00", "horaFin", "15:00"))))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.codigo").value("REGLA_NEGOCIO"));
    }

    @Test
    void horarioConFinAntesDelInicioEsInvalido() throws Exception {
        var nico = profesional("Nico", servicio("Corte", 30, "550.00"));

        mvc.perform(conToken(put("/api/v1/profesionales/{id}/horarios", nico.id()), nico.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("horarios", List.of(
                                Map.of("diaSemana", "LUNES", "horaInicio", "13:00", "horaFin", "09:00"))))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores[0].mensaje").value("horaInicio debe ser anterior a horaFin"));
    }

    @Test
    void profesionalNoPuedeModificarLaAgendaDeOtro() throws Exception {
        var corte = servicio("Corte", 30, "550.00");
        var nico = profesional("Nico", corte);
        var sofi = profesional("Sofi", corte);

        mvc.perform(conToken(put("/api/v1/profesionales/{id}/horarios", sofi.id()), nico.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("horarios", List.of()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void bloqueoSeCreaListaYElimina() throws Exception {
        var nico = profesional("Nico", servicio("Corte", 30, "550.00"));

        String respuesta = mvc.perform(conToken(post("/api/v1/profesionales/{id}/bloqueos", nico.id()), tokenAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("desde", "2030-03-11T00:00:00", "hasta", "2030-03-16T00:00:00",
                                "motivo", "Vacaciones"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.desde").value("2030-03-11T00:00:00-03:00"))
                .andReturn().getResponse().getContentAsString();
        long bloqueoId = leer(respuesta).get("id").asLong();

        mvc.perform(conToken(get("/api/v1/profesionales/{id}/bloqueos", nico.id()), nico.token()))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].motivo").value("Vacaciones"));

        mvc.perform(conToken(delete("/api/v1/profesionales/{id}/bloqueos/{b}", nico.id(), bloqueoId), nico.token()))
                .andExpect(status().isNoContent());
        mvc.perform(conToken(get("/api/v1/profesionales/{id}/bloqueos", nico.id()), nico.token()))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void bloqueoConFechasInvertidasEsInvalido() throws Exception {
        var nico = profesional("Nico", servicio("Corte", 30, "550.00"));

        mvc.perform(conToken(post("/api/v1/profesionales/{id}/bloqueos", nico.id()), nico.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("desde", "2030-03-16T00:00:00", "hasta", "2030-03-11T00:00:00",
                                "motivo", "Error"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void bloqueoSobreTurnosReservadosDevuelve409() throws Exception {
        var corte = servicio("Corte", 30, "550.00");
        var nico = profesional("Nico", corte);
        reservarOk(nuevoCliente("Ana Gomez"), nico.id(), corte.getId(), LUNES.plusDays(1).atTime(10, 0));

        mvc.perform(conToken(post("/api/v1/profesionales/{id}/bloqueos", nico.id()), nico.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(aJson(Map.of("desde", "2030-03-05T00:00:00", "hasta", "2030-03-06T00:00:00",
                                "motivo", "Trámite"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Hay 1 turno(s) reservado(s) en ese período: cancelalos antes de bloquearlo"));
    }
}
