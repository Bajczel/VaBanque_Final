package com.vabanque.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {

    /** Wall clock for lifecycle timestamps (idle eviction etc.); precise game timing uses {@code ServerClock}. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
