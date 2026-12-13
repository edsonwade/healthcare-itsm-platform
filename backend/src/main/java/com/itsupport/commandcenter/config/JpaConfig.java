package com.itsupport.commandcenter.config;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * JPA auditing (DATABASE_ARCHITECTURE.md §9): fills {@code created_at/by} and
 * {@code updated_at/by} of every audited entity.
 *
 * <p>Times come from the application {@link Clock}, truncated to microseconds so the value in
 * memory equals the stored value on PostgreSQL and Oracle (both keep 6 fractional digits).
 * Until authentication exists (TASK-011) every change is attributed to {@link #SYSTEM_AUDITOR}.
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
public class JpaConfig {

    /** Auditor recorded when no user is authenticated. */
    public static final String SYSTEM_AUDITOR = "system";

    @Bean
    public AuditorAware<String> auditorProvider() {
        return () -> Optional.of(SYSTEM_AUDITOR);
    }

    @Bean
    public DateTimeProvider auditingDateTimeProvider(Clock clock) {
        return () -> Optional.of(Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
    }
}
