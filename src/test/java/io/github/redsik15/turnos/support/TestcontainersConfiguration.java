package io.github.redsik15.turnos.support;

import java.time.Instant;
import java.time.ZoneId;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * PostgreSQL real en Docker (misma versión que producción) para que los tests ejerciten
 * Flyway, el EXCLUDE constraint y las consultas nativas tal como corren en serio.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));
    }

    @Bean
    @Primary
    TestClock testClock() {
        return new TestClock(ZoneId.of("America/Montevideo"), Instant.parse("2030-03-04T12:00:00Z"));
    }
}
