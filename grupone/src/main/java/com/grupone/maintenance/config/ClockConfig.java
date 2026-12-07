package com.grupone.maintenance.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {

    /** Reloj del sistema; inyectable para poder fijar la fecha en las pruebas. */
    @Bean
    Clock clock() {
        return Clock.systemDefaultZone();
    }
}
