package io.github.redsik15.turnos.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Reloj controlable desde los tests de integración (reemplaza al reloj del sistema). */
public class TestClock extends Clock {

    private final ZoneId zona;
    private volatile Instant ahora;

    public TestClock(ZoneId zona, Instant ahora) {
        this.zona = zona;
        this.ahora = ahora;
    }

    public void fijar(LocalDateTime local) {
        this.ahora = local.atZone(zona).toInstant();
    }

    public void avanzar(Duration duracion) {
        this.ahora = ahora.plus(duracion);
    }

    @Override
    public ZoneId getZone() {
        return zona;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(ahora, zone);
    }

    @Override
    public Instant instant() {
        return ahora;
    }
}
