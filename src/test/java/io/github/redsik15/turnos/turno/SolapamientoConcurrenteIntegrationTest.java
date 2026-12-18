package io.github.redsik15.turnos.turno;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.redsik15.turnos.auth.UsuarioRepository;
import io.github.redsik15.turnos.disponibilidad.OcupacionRepository;
import io.github.redsik15.turnos.servicio.Servicio;
import io.github.redsik15.turnos.support.IntegrationTest;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Verifica la garantía de no-solapamiento a nivel base de datos (EXCLUDE constraint con btree_gist),
 * que es la que protege ante reservas simultáneas que pasan juntas la validación de la aplicación.
 */
class SolapamientoConcurrenteIntegrationTest extends IntegrationTest {

    private static final LocalDateTime MARTES_10 = LUNES.plusDays(1).atTime(10, 0);

    @Autowired
    private UsuarioRepository usuarios;

    @MockitoSpyBean
    private OcupacionRepository ocupacion;

    private Servicio corte;
    private ProfesionalDePrueba nico;
    private ProfesionalDePrueba sofi;

    @BeforeEach
    void datos() throws Exception {
        corte = servicio("Corte", 30, "550.00");
        nico = profesional("Nico", corte);
        sofi = profesional("Sofi", corte);
    }

    @Test
    void laBaseRechazaTurnosSuperpuestosDelMismoProfesionalAunqueSeSalteeLaAplicacion() throws Exception {
        nuevoCliente("Ana Gomez");
        nuevoCliente("Beto Diaz");
        insertarDirecto("ana.gomez@test.uy", nico.id(), MARTES_10, MARTES_10.plusMinutes(30), "RESERVADO");

        assertThatThrownBy(() -> insertarDirecto("beto.diaz@test.uy", nico.id(), MARTES_10.plusMinutes(15),
                MARTES_10.plusMinutes(45), "RESERVADO"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(ex -> {
                    SQLException sql = (SQLException) ex.getCause();
                    assertThat(sql.getSQLState()).isEqualTo("23P01");
                    assertThat(sql.getMessage()).contains("ex_turnos_profesional_sin_solapamiento");
                });
    }

    @Test
    void laBaseRechazaTurnosSuperpuestosDelMismoCliente() throws Exception {
        nuevoCliente("Ana Gomez");
        insertarDirecto("ana.gomez@test.uy", nico.id(), MARTES_10, MARTES_10.plusMinutes(30), "RESERVADO");

        assertThatThrownBy(() -> insertarDirecto("ana.gomez@test.uy", sofi.id(), MARTES_10.plusMinutes(15),
                MARTES_10.plusMinutes(45), "RESERVADO"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ex_turnos_cliente_sin_solapamiento");
    }

    @Test
    void losTurnosCanceladosYLosContiguosNoCuentanComoSolapamiento() throws Exception {
        nuevoCliente("Ana Gomez");
        nuevoCliente("Beto Diaz");
        insertarDirecto("ana.gomez@test.uy", nico.id(), MARTES_10, MARTES_10.plusMinutes(30), "CANCELADO");
        insertarDirecto("beto.diaz@test.uy", nico.id(), MARTES_10, MARTES_10.plusMinutes(30), "RESERVADO");
        // [10:30, 11:00) es contiguo a [10:00, 10:30): rango semiabierto, no se superponen.
        insertarDirecto("ana.gomez@test.uy", nico.id(), MARTES_10.plusMinutes(30), MARTES_10.plusMinutes(60),
                "RESERVADO");

        assertThat(jdbc.queryForObject("select count(*) from turnos", Integer.class)).isEqualTo(3);
    }

    @Test
    void reservasSimultaneasDelMismoHorarioSoloDejanPasarUna() throws Exception {
        int intentos = 8;
        List<String> clientes = new ArrayList<>();
        for (int i = 0; i < intentos; i++) {
            clientes.add(nuevoCliente("Cliente " + i));
        }
        CountDownLatch largada = new CountDownLatch(1);
        List<Callable<Integer>> tareas = clientes.stream()
                .<Callable<Integer>>map(token -> () -> {
                    largada.await();
                    return reservar(token, nico.id(), corte.getId(), MARTES_10)
                            .andReturn().getResponse().getStatus();
                })
                .toList();

        List<Integer> estados = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(intentos)) {
            List<Future<Integer>> futuros = tareas.stream().map(pool::submit).toList();
            largada.countDown();
            for (Future<Integer> futuro : futuros) {
                estados.add(futuro.get());
            }
        }

        Map<Integer, Long> porEstado = estados.stream()
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        assertThat(porEstado).containsEntry(201, 1L).containsEntry(409, (long) intentos - 1).hasSize(2);
        assertThat(jdbc.queryForObject("select count(*) from turnos where estado = 'RESERVADO'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void siLaValidacionDeLaAppNoVeElConflictoLaBaseLoRechazaYSeInformaComo409() throws Exception {
        // Simulamos la carrera de forma determinística: la consulta de ocupación de la app "llega tarde"
        // y no ve el turno ya insertado, así que el rechazo tiene que venir del EXCLUDE constraint.
        nuevoCliente("Beto Diaz");
        String ana = nuevoCliente("Ana Gomez");
        insertarDirecto("beto.diaz@test.uy", nico.id(), MARTES_10, MARTES_10.plusMinutes(30), "RESERVADO");
        doReturn(List.of()).when(ocupacion).ocupadosDelProfesional(any(), any(), any());

        reservar(ana, nico.id(), corte.getId(), MARTES_10.plusMinutes(15))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("TURNO_SUPERPUESTO"))
                .andExpect(jsonPath("$.constraint").value("ex_turnos_profesional_sin_solapamiento"))
                .andExpect(jsonPath("$.detail").value("El profesional ya tiene un turno en ese horario"));
        assertThat(jdbc.queryForObject("select count(*) from turnos", Integer.class)).isEqualTo(1);
    }

    private void insertarDirecto(String emailCliente, Long profesionalId, LocalDateTime inicio, LocalDateTime fin,
            String estado) {
        Long clienteId = usuarios.findByEmail(emailCliente).orElseThrow().getId();
        jdbc.update("""
                insert into turnos (cliente_id, profesional_id, servicio_id, inicio, fin, estado, precio)
                values (?, ?, ?, ?, ?, ?, 550)
                """, clienteId, profesionalId, corte.getId(), offset(inicio), offset(fin), estado);
    }

    private static OffsetDateTime offset(LocalDateTime local) {
        return local.atZone(ZONA).toOffsetDateTime();
    }
}
