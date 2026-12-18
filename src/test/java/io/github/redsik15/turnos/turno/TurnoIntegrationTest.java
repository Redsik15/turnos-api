package io.github.redsik15.turnos.turno;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.redsik15.turnos.servicio.Servicio;
import io.github.redsik15.turnos.support.IntegrationTest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/**
 * Flujo completo de turnos sobre la API real. El reloj está fijo en el lunes 4/3/2030 a las 09:00;
 * los profesionales atienden de lunes a viernes de 09-13 y 14-19.
 */
class TurnoIntegrationTest extends IntegrationTest {

    private static final LocalDateTime MARTES_10 = LUNES.plusDays(1).atTime(10, 0);

    private Servicio corte;
    private Servicio color;
    private ProfesionalDePrueba nico;
    private ProfesionalDePrueba sofi;
    private String ana;

    @BeforeEach
    void datos() throws Exception {
        corte = servicio("Corte", 30, "550.00");
        color = servicio("Color", 90, "1600.00");
        nico = profesional("Nico", corte, color);
        sofi = profesional("Sofi", corte);
        ana = nuevoCliente("Ana Gomez");
    }

    @Nested
    class Reserva {

        @Test
        void clienteReservaUnTurnoLibre() throws Exception {
            reservar(ana, nico.id(), corte.getId(), MARTES_10)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.estado").value("RESERVADO"))
                    .andExpect(jsonPath("$.inicio").value("2030-03-05T10:00:00-03:00"))
                    .andExpect(jsonPath("$.fin").value("2030-03-05T10:30:00-03:00"))
                    .andExpect(jsonPath("$.precio").value(550.00))
                    .andExpect(jsonPath("$.profesional.nombre").value("Nico"))
                    .andExpect(jsonPath("$.cliente.nombre").value("Ana Gomez"));

            mvc.perform(conToken(get("/api/v1/turnos/mios"), ana))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElementos").value(1))
                    .andExpect(jsonPath("$.contenido[0].servicio.nombre").value("Corte"));
        }

        @Test
        void elTurnoReservadoDesapareceDeLaDisponibilidad() throws Exception {
            disponibilidad(nico.id(), corte.getId(), "2030-03-05")
                    .andExpect(jsonPath("$.slots", hasSize(34)))
                    .andExpect(jsonPath("$.slots[*].inicio", hasItem("2030-03-05T10:00:00-03:00")));

            reservarOk(ana, nico.id(), corte.getId(), MARTES_10);

            // Caen 10:00 y también 09:45 y 10:15, que se superponen con el nuevo turno.
            disponibilidad(nico.id(), corte.getId(), "2030-03-05")
                    .andExpect(jsonPath("$.slots", hasSize(31)))
                    .andExpect(jsonPath("$.slots[*].inicio", not(hasItem("2030-03-05T10:00:00-03:00"))))
                    .andExpect(jsonPath("$.slots[*].inicio", not(hasItem("2030-03-05T09:45:00-03:00"))));
        }

        @Test
        void disponibilidadDeHoyNoOfreceHorariosPasados() throws Exception {
            clock.fijar(LUNES.atTime(18, 0));

            disponibilidad(nico.id(), corte.getId(), "2030-03-04")
                    .andExpect(jsonPath("$.slots", hasSize(3)))
                    .andExpect(jsonPath("$.slots[0].inicio").value("2030-03-04T18:00:00-03:00"));
        }

        @Test
        void disponibilidadDeUnServicioQueElProfesionalNoOfreceDevuelve422() throws Exception {
            disponibilidad(sofi.id(), color.getId(), "2030-03-05")
                    .andExpect(status().isUnprocessableContent());
        }

        @Test
        void horarioOcupadoPorOtroClienteDevuelve409() throws Exception {
            reservarOk(nuevoCliente("Beto Diaz"), nico.id(), corte.getId(), MARTES_10);

            reservar(ana, nico.id(), corte.getId(), MARTES_10.plusMinutes(15))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value("El profesional ya tiene un turno en ese horario"));
        }

        @Test
        void clienteNoPuedeTenerDosTurnosSuperpuestosConDistintosProfesionales() throws Exception {
            reservarOk(ana, nico.id(), corte.getId(), MARTES_10);

            reservar(ana, sofi.id(), corte.getId(), MARTES_10.plusMinutes(15))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value("Ya tenés otro turno que se superpone con ese horario"));
        }

        @Test
        void turnoCanceladoLiberaElHorario() throws Exception {
            Long id = reservarOk(ana, nico.id(), corte.getId(), MARTES_10);
            cancelar(id, ana).andExpect(status().isOk());

            reservar(nuevoCliente("Beto Diaz"), nico.id(), corte.getId(), MARTES_10)
                    .andExpect(status().isCreated());
        }

        @Test
        void noSePuedeReservarEnElPasado() throws Exception {
            reservar(ana, nico.id(), corte.getId(), LUNES.minusDays(7).atTime(10, 0))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value("No se puede reservar un turno en el pasado"));
        }

        @Test
        void noSePuedeReservarFueraDelHorarioLaboral() throws Exception {
            // 12:45 + 30 min cruza el corte de 13 a 14.
            reservar(ana, nico.id(), corte.getId(), LUNES.plusDays(1).atTime(12, 45))
                    .andExpect(status().isUnprocessableContent());
            // Sábado: no atiende.
            reservar(ana, nico.id(), corte.getId(), LUNES.plusDays(5).atTime(10, 0))
                    .andExpect(status().isUnprocessableContent());
        }

        @Test
        void noSePuedeReservarDuranteUnBloqueo() throws Exception {
            mvc.perform(conToken(post("/api/v1/profesionales/{id}/bloqueos", nico.id()), nico.token())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(aJson(Map.of("desde", "2030-03-05T00:00:00", "hasta", "2030-03-06T00:00:00",
                                    "motivo", "Feriado"))))
                    .andExpect(status().isCreated());

            reservar(ana, nico.id(), corte.getId(), MARTES_10)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value("El profesional no atiende en esa fecha (bloqueo de agenda)"));
            disponibilidad(nico.id(), corte.getId(), "2030-03-05").andExpect(jsonPath("$.slots", hasSize(0)));
        }

        @Test
        void noSePuedeReservarUnServicioQueElProfesionalNoOfrece() throws Exception {
            reservar(ana, sofi.id(), color.getId(), MARTES_10)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value("El profesional no ofrece ese servicio"));
        }

        @Test
        void reservaSinDatosObligatoriosDevuelve400() throws Exception {
            mvc.perform(conToken(post("/api/v1/turnos"), ana)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errores", hasSize(3)));
        }

        @Test
        void soloLosClientesPuedenReservar() throws Exception {
            reservar(nico.token(), nico.id(), corte.getId(), MARTES_10).andExpect(status().isForbidden());
            reservar(tokenAdmin(), nico.id(), corte.getId(), MARTES_10).andExpect(status().isForbidden());
        }

        @Test
        void reservarSinTokenDevuelve401() throws Exception {
            mvc.perform(post("/api/v1/turnos").contentType(MediaType.APPLICATION_JSON).content("{}"))
                    .andExpect(status().isUnauthorized());
        }
    }

    @Nested
    class Cancelacion {

        @Test
        void clienteCancelaConMasDeDosHorasDeAnticipacion() throws Exception {
            Long id = reservarOk(ana, nico.id(), corte.getId(), LUNES.atTime(11, 0));

            cancelar(id, ana)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("CANCELADO"));
        }

        @Test
        void clienteNoPuedeCancelarDentroDeLasDosHorasPrevias() throws Exception {
            Long id = reservarOk(ana, nico.id(), corte.getId(), LUNES.atTime(10, 30));

            cancelar(id, ana)
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value("Los turnos se pueden cancelar hasta 2 h antes del inicio"));
        }

        @Test
        void elProfesionalPuedeCancelarAunqueFalteMenosDeDosHoras() throws Exception {
            Long id = reservarOk(ana, nico.id(), corte.getId(), LUNES.atTime(10, 30));

            cancelar(id, nico.token()).andExpect(status().isOk());
        }

        @Test
        void otroClienteNoPuedeCancelarUnTurnoAjeno() throws Exception {
            Long id = reservarOk(ana, nico.id(), corte.getId(), MARTES_10);

            cancelar(id, nuevoCliente("Beto Diaz")).andExpect(status().isForbidden());
            cancelar(id, sofi.token()).andExpect(status().isForbidden());
        }

        @Test
        void turnoYaCanceladoDevuelve409() throws Exception {
            Long id = reservarOk(ana, nico.id(), corte.getId(), MARTES_10);
            cancelar(id, ana).andExpect(status().isOk());

            cancelar(id, ana).andExpect(status().isConflict());
        }

        @Test
        void turnoInexistenteDevuelve404() throws Exception {
            cancelar(12345L, ana).andExpect(status().isNotFound());
        }
    }

    @Nested
    class EstadoYAgenda {

        @Test
        void profesionalMarcaCompletadoUnaVezEmpezadoElTurno() throws Exception {
            Long id = reservarOk(ana, nico.id(), corte.getId(), LUNES.atTime(10, 0));

            cambiarEstado(id, nico.token(), "COMPLETADO").andExpect(status().isUnprocessableContent());

            clock.avanzar(Duration.ofMinutes(75)); // 10:15
            cambiarEstado(id, nico.token(), "COMPLETADO")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("COMPLETADO"));
        }

        @Test
        void adminPuedeMarcarAusente() throws Exception {
            Long id = reservarOk(ana, nico.id(), corte.getId(), LUNES.atTime(10, 0));
            clock.avanzar(Duration.ofHours(2));

            cambiarEstado(id, tokenAdmin(), "AUSENTE")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.estado").value("AUSENTE"));
        }

        @Test
        void clienteNoPuedeCambiarElEstado() throws Exception {
            Long id = reservarOk(ana, nico.id(), corte.getId(), LUNES.atTime(10, 0));
            clock.avanzar(Duration.ofHours(2));

            cambiarEstado(id, ana, "COMPLETADO").andExpect(status().isForbidden());
        }

        @Test
        void otroProfesionalNoPuedeCambiarElEstado() throws Exception {
            Long id = reservarOk(ana, nico.id(), corte.getId(), LUNES.atTime(10, 0));
            clock.avanzar(Duration.ofHours(2));

            cambiarEstado(id, sofi.token(), "COMPLETADO").andExpect(status().isForbidden());
        }

        @Test
        void noSePuedeUsarElCambioDeEstadoParaCancelar() throws Exception {
            Long id = reservarOk(ana, nico.id(), corte.getId(), LUNES.atTime(10, 0));
            clock.avanzar(Duration.ofHours(2));

            cambiarEstado(id, nico.token(), "CANCELADO").andExpect(status().isUnprocessableContent());
        }

        @Test
        void agendaDelProfesionalMuestraSoloSusTurnosOrdenados() throws Exception {
            String beto = nuevoCliente("Beto Diaz");
            reservarOk(beto, nico.id(), corte.getId(), MARTES_10.plusHours(5));
            reservarOk(ana, nico.id(), corte.getId(), MARTES_10);
            reservarOk(ana, sofi.id(), corte.getId(), MARTES_10.plusDays(1));

            mvc.perform(conToken(get("/api/v1/profesionales/me/agenda"), nico.token())
                            .param("desde", "2030-03-04").param("hasta", "2030-03-08"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[0].cliente.nombre").value("Ana Gomez"))
                    .andExpect(jsonPath("$[1].cliente.nombre").value("Beto Diaz"));
        }

        @Test
        void agendaConRangoInvertidoDevuelve422() throws Exception {
            mvc.perform(conToken(get("/api/v1/profesionales/me/agenda"), nico.token())
                            .param("desde", "2030-03-08").param("hasta", "2030-03-04"))
                    .andExpect(status().isUnprocessableContent());
        }

        @Test
        void clienteNoTieneAgendaDeProfesional() throws Exception {
            mvc.perform(conToken(get("/api/v1/profesionales/me/agenda"), ana)).andExpect(status().isForbidden());
        }

        @Test
        void turnoSoloEsVisibleParaSusParticipantes() throws Exception {
            Long id = reservarOk(ana, nico.id(), corte.getId(), MARTES_10);

            mvc.perform(conToken(get("/api/v1/turnos/{id}", id), ana)).andExpect(status().isOk());
            mvc.perform(conToken(get("/api/v1/turnos/{id}", id), nico.token())).andExpect(status().isOk());
            mvc.perform(conToken(get("/api/v1/turnos/{id}", id), tokenAdmin())).andExpect(status().isOk());
            mvc.perform(conToken(get("/api/v1/turnos/{id}", id), sofi.token())).andExpect(status().isForbidden());
        }
    }

    @Nested
    class Administracion {

        @Test
        void adminFiltraYPaginaTurnos() throws Exception {
            String beto = nuevoCliente("Beto Diaz");
            reservarOk(ana, nico.id(), corte.getId(), MARTES_10);
            reservarOk(ana, nico.id(), corte.getId(), MARTES_10.plusHours(1));
            reservarOk(beto, sofi.id(), corte.getId(), MARTES_10);
            Long cancelado = reservarOk(beto, nico.id(), corte.getId(), MARTES_10.plusDays(1));
            cancelar(cancelado, beto).andExpect(status().isOk());
            String admin = tokenAdmin();

            mvc.perform(conToken(get("/api/v1/turnos"), admin)
                            .param("profesionalId", nico.id().toString())
                            .param("estado", "RESERVADO")
                            .param("size", "1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElementos").value(2))
                    .andExpect(jsonPath("$.totalPaginas").value(2))
                    .andExpect(jsonPath("$.contenido", hasSize(1)))
                    .andExpect(jsonPath("$.contenido[0].inicio").value("2030-03-05T11:00:00-03:00"));

            mvc.perform(conToken(get("/api/v1/turnos"), admin)
                            .param("desde", "2030-03-06").param("hasta", "2030-03-06"))
                    .andExpect(jsonPath("$.totalElementos").value(1))
                    .andExpect(jsonPath("$.contenido[0].estado").value("CANCELADO"));
        }

        @Test
        void listadoGeneralEsSoloParaAdmin() throws Exception {
            mvc.perform(conToken(get("/api/v1/turnos"), ana)).andExpect(status().isForbidden());
            mvc.perform(conToken(get("/api/v1/turnos"), nico.token())).andExpect(status().isForbidden());
        }

        @Test
        void ordenarPorUnCampoInexistenteDevuelve400() throws Exception {
            mvc.perform(conToken(get("/api/v1/turnos"), tokenAdmin()).param("sort", "inexistente"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("ORDEN_INVALIDO"));
        }

        @Test
        void estadisticasResumenEstadosIngresosYProfesionalMasReservado() throws Exception {
            String beto = nuevoCliente("Beto Diaz");
            Long completado = reservarOk(ana, nico.id(), color.getId(), LUNES.atTime(10, 0));
            reservarOk(beto, nico.id(), corte.getId(), MARTES_10);
            reservarOk(ana, sofi.id(), corte.getId(), LUNES.plusMonths(1).atTime(10, 0));
            Long cancelado = reservarOk(beto, sofi.id(), corte.getId(), MARTES_10.plusDays(1));
            cancelar(cancelado, beto).andExpect(status().isOk());
            clock.avanzar(Duration.ofHours(3));
            cambiarEstado(completado, nico.token(), "COMPLETADO").andExpect(status().isOk());

            mvc.perform(conToken(get("/api/v1/admin/estadisticas"), tokenAdmin()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.turnosPorEstado.RESERVADO").value(2))
                    .andExpect(jsonPath("$.turnosPorEstado.COMPLETADO").value(1))
                    .andExpect(jsonPath("$.turnosPorEstado.CANCELADO").value(1))
                    .andExpect(jsonPath("$.turnosPorEstado.AUSENTE").value(0))
                    .andExpect(jsonPath("$.ingresosPorMes", hasSize(2)))
                    .andExpect(jsonPath("$.ingresosPorMes[0].mes").value("2030-03"))
                    .andExpect(jsonPath("$.ingresosPorMes[0].ingresos").value(2150.00))
                    .andExpect(jsonPath("$.ingresosPorMes[1].mes").value("2030-04"))
                    .andExpect(jsonPath("$.profesionalMasReservado.nombre").value("Nico"))
                    .andExpect(jsonPath("$.profesionalMasReservado.turnos").value(2));
        }

        @Test
        void estadisticasSonSoloParaAdmin() throws Exception {
            mvc.perform(conToken(get("/api/v1/admin/estadisticas"), nico.token())).andExpect(status().isForbidden());
        }
    }

    private ResultActions disponibilidad(Long profesionalId, Long servicioId, String fecha) throws Exception {
        return mvc.perform(get("/api/v1/profesionales/{id}/disponibilidad", profesionalId)
                .param("fecha", fecha)
                .param("servicioId", servicioId.toString()));
    }

    private ResultActions cancelar(Long turnoId, String token) throws Exception {
        return mvc.perform(conToken(patch("/api/v1/turnos/{id}/cancelar", turnoId), token));
    }

    private ResultActions cambiarEstado(Long turnoId, String token, String estado) throws Exception {
        return mvc.perform(conToken(patch("/api/v1/turnos/{id}/estado", turnoId), token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(aJson(Map.of("estado", estado))));
    }
}
