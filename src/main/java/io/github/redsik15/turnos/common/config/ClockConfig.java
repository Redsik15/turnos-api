package io.github.redsik15.turnos.common.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Reloj inyectable: toda regla que depende de "ahora" lo usa, así los tests pueden fijar el tiempo.
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    @Bean
    Clock clock(AppProperties properties) {
        return Clock.system(properties.zonaHoraria());
    }
}
