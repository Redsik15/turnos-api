package io.github.redsik15.turnos.common.metricas;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Métricas de negocio de turnos, expuestas en {@code /actuator/prometheus}.
 * <ul>
 *   <li>{@code turnos_reservados_total}</li>
 *   <li>{@code turnos_cancelados_total{cancelado_por="cliente|profesional|admin"}}</li>
 *   <li>{@code turnos_reserva_rechazada_total{motivo="..."}} (ver {@link MotivoRechazo})</li>
 * </ul>
 * Todas las series se registran al arrancar (en 0) para que {@code rate()} e {@code increase()}
 * funcionen desde el primer scrape. Los éxitos se cuentan recién cuando la transacción confirma,
 * así un rollback no infla los números.
 */
@Component
public class MetricasTurnos {

    /** Por qué se rechazó un intento de reserva. Cardinalidad acotada a propósito. */
    public enum MotivoRechazo {
        EN_EL_PASADO,
        FUERA_DE_HORARIO,
        BLOQUEO_AGENDA,
        PROFESIONAL_OCUPADO,
        CLIENTE_SUPERPUESTO,
        /** Dos reservas simultáneas pasaron la validación y la base rechazó la segunda (EXCLUDE constraint). */
        CONCURRENCIA,
        /** Profesional o servicio inactivo, o el profesional no ofrece ese servicio. */
        PROFESIONAL_O_SERVICIO_NO_DISPONIBLE;

        String etiqueta() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Quién canceló el turno. */
    public enum CanceladoPor {
        CLIENTE, PROFESIONAL, ADMIN;

        String etiqueta() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final Counter reservados;
    private final Map<CanceladoPor, Counter> cancelados = new EnumMap<>(CanceladoPor.class);
    private final Map<MotivoRechazo, Counter> rechazos = new EnumMap<>(MotivoRechazo.class);

    public MetricasTurnos(MeterRegistry registry) {
        this.reservados = Counter.builder("turnos.reservados")
                .description("Turnos reservados con éxito")
                .register(registry);
        for (CanceladoPor quien : CanceladoPor.values()) {
            cancelados.put(quien, Counter.builder("turnos.cancelados")
                    .description("Turnos cancelados, según quién los canceló")
                    .tag("cancelado_por", quien.etiqueta())
                    .register(registry));
        }
        for (MotivoRechazo motivo : MotivoRechazo.values()) {
            rechazos.put(motivo, Counter.builder("turnos.reserva.rechazada")
                    .description("Intentos de reserva rechazados, por motivo")
                    .tag("motivo", motivo.etiqueta())
                    .register(registry));
        }
    }

    public void turnoReservado() {
        alConfirmar(reservados::increment);
    }

    public void turnoCancelado(CanceladoPor quien) {
        alConfirmar(cancelados.get(quien)::increment);
    }

    /** Se cuenta en el momento: el rechazo ocurre aunque la transacción termine en rollback. */
    public void reservaRechazada(MotivoRechazo motivo) {
        rechazos.get(motivo).increment();
    }

    private static void alConfirmar(Runnable accion) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    accion.run();
                }
            });
        } else {
            accion.run();
        }
    }
}
