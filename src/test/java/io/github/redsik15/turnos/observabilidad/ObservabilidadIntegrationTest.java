package io.github.redsik15.turnos.observabilidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.redsik15.turnos.servicio.Servicio;
import io.github.redsik15.turnos.support.IntegrationTest;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Endpoints de observabilidad: probes y scrape de Prometheus públicos, métricas HTTP con histograma
 * y métricas de negocio de turnos. El registro de métricas es compartido entre tests (mismo contexto),
 * por eso se comparan diferencias y no valores absolutos.
 */
class ObservabilidadIntegrationTest extends IntegrationTest {

    private static final LocalDateTime MARTES_10 = LUNES.plusDays(1).atTime(10, 0);

    @Autowired
    private MeterRegistry registry;

    private Servicio corte;
    private ProfesionalDePrueba nico;
    private String ana;

    @BeforeEach
    void datos() throws Exception {
        corte = servicio("Corte", 30, "550.00");
        nico = profesional("Nico", corte);
        ana = nuevoCliente("Ana Gomez");
    }

    @Test
    void healthYProbesSonPublicos() throws Exception {
        mvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void prometheusEsPublicoYExponeMetricasHttpYDeNegocio() throws Exception {
        reservarOk(ana, nico.id(), corte.getId(), MARTES_10);

        String metricas = mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/plain"))
                .andReturn().getResponse().getContentAsString();

        assertThat(metricas)
                .contains("http_server_requests_seconds_count{")
                // Histograma habilitado: hay buckets para calcular p95 con histogram_quantile().
                .contains("http_server_requests_seconds_bucket{")
                .contains("application=\"turnos-api\"")
                .contains("uri=\"/api/v1/turnos\"")
                .contains("turnos_reservados_total{")
                .contains("turnos_cancelados_total{application=\"turnos-api\",cancelado_por=\"cliente\"}")
                .contains("turnos_reserva_rechazada_total{application=\"turnos-api\",motivo=\"fuera_de_horario\"}")
                .contains("jvm_memory_used_bytes");
    }

    @Test
    void cuentaReservasCancelacionesYRechazos() throws Exception {
        double reservados = contador("turnos.reservados", null, null);
        double canceladosPorProfesional = contador("turnos.cancelados", "cancelado_por", "profesional");
        double fueraDeHorario = contador("turnos.reserva.rechazada", "motivo", "fuera_de_horario");
        double profesionalOcupado = contador("turnos.reserva.rechazada", "motivo", "profesional_ocupado");
        double enElPasado = contador("turnos.reserva.rechazada", "motivo", "en_el_pasado");

        Long id = reservarOk(ana, nico.id(), corte.getId(), MARTES_10);
        reservar(nuevoCliente("Beto Diaz"), nico.id(), corte.getId(), MARTES_10)
                .andExpect(status().isConflict());
        reservar(ana, nico.id(), corte.getId(), LUNES.plusDays(5).atTime(10, 0)) // sábado
                .andExpect(status().isUnprocessableContent());
        reservar(ana, nico.id(), corte.getId(), LUNES.minusDays(1).atTime(10, 0))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(conToken(patch("/api/v1/turnos/{id}/cancelar", id), nico.token()))
                .andExpect(status().isOk());

        assertThat(contador("turnos.reservados", null, null)).isEqualTo(reservados + 1);
        assertThat(contador("turnos.cancelados", "cancelado_por", "profesional"))
                .isEqualTo(canceladosPorProfesional + 1);
        assertThat(contador("turnos.reserva.rechazada", "motivo", "fuera_de_horario")).isEqualTo(fueraDeHorario + 1);
        assertThat(contador("turnos.reserva.rechazada", "motivo", "profesional_ocupado"))
                .isEqualTo(profesionalOcupado + 1);
        assertThat(contador("turnos.reserva.rechazada", "motivo", "en_el_pasado")).isEqualTo(enElPasado + 1);
    }

    @Test
    void reservaFallidaNoCuentaComoReservada() throws Exception {
        double reservados = contador("turnos.reservados", null, null);
        double superpuesto = contador("turnos.reserva.rechazada", "motivo", "cliente_superpuesto");
        ProfesionalDePrueba sofi = profesional("Sofi", corte);

        reservarOk(ana, nico.id(), corte.getId(), MARTES_10);
        reservar(ana, sofi.id(), corte.getId(), MARTES_10.plusMinutes(15))
                .andExpect(status().isConflict());

        assertThat(contador("turnos.reservados", null, null)).isEqualTo(reservados + 1);
        assertThat(contador("turnos.reserva.rechazada", "motivo", "cliente_superpuesto")).isEqualTo(superpuesto + 1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/env", "/actuator/beans", "/actuator/metrics", "/actuator/heapdump",
            "/actuator/configprops", "/actuator/loggers"})
    void elRestoDelActuatorNoEstaExpuesto(String ruta) throws Exception {
        // Anónimo: la regla general exige token.
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        // Incluso un admin recibe 404: el endpoint no existe por web.
        mvc.perform(conToken(get(ruta), tokenAdmin())).andExpect(status().isNotFound());
    }

    @Test
    void elIndiceDelActuatorSoloListaLoExpuesto() throws Exception {
        mvc.perform(conToken(get("/actuator"), tokenAdmin()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/actuator/prometheus")))
                .andExpect(content().string(not(containsString("/actuator/env"))));
    }

    private double contador(String nombre, String tag, String valor) {
        var busqueda = registry.find(nombre);
        if (tag != null) {
            busqueda = busqueda.tag(tag, valor);
        }
        var counter = busqueda.counter();
        assertThat(counter).as("contador %s", nombre).isNotNull();
        return counter.count();
    }
}
