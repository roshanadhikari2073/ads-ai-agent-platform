package com.adsagent.infrastructure.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PostgresConfig {

    @Bean
    public Clock systemClock() {
        return Clock.systemUTC();
    }
}
