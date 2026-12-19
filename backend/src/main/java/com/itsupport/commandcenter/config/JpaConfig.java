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
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * JPA auditing (DATABASE_ARCHITECTURE.md §9): fills {@code created_at/by} and
 * {@code updated_at/by} of every audited entity.
 *
 * <p>Times come from the application {@link Clock}, truncated to microseconds so the value in
 * memory equals the stored value on PostgreSQL and Oracle (both keep 6 fractional digits).
 * A change made in an authenticated request is attributed to the user id of the access token
 * (claim {@code sub}); anything else (start-up, sign-in, scheduled jobs) to {@link #SYSTEM_AUDITOR}.
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing(auditorAwareRef = "auditorProvider", dateTimeProviderRef = "auditingDateTimeProvider")
public class JpaConfig {

    /** Auditor recorded when no user is authenticated. */
    public static final String SYSTEM_AUDITOR = "system";

    @Bean
    public AuditorAware<String> auditorProvider() {
        return () -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof JwtAuthenticationToken token && token.isAuthenticated()) {
                return Optional.of(token.getName());
            }
            return Optional.of(SYSTEM_AUDITOR);
        };
    }

    @Bean
    public DateTimeProvider auditingDateTimeProvider(Clock clock) {
        return () -> Optional.of(Instant.now(clock).truncatedTo(ChronoUnit.MICROS));
    }
}
