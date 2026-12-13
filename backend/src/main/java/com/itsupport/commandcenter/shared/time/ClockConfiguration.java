package com.itsupport.commandcenter.shared.time;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the single application {@link Clock} (UTC). Code that needs the current time injects
 * it and never calls {@code Instant.now()} without it; tests replace it with a fixed clock.
 */
@Configuration(proxyBeanMethods = false)
public class ClockConfiguration {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
