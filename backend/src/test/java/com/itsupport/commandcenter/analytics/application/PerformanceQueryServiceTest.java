package com.itsupport.commandcenter.analytics.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort;
import com.itsupport.commandcenter.analytics.application.query.PerformanceQuery;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfigRepository;
import com.itsupport.commandcenter.identity.application.CurrentUserQueryService;
import com.itsupport.commandcenter.identity.application.CurrentUserView;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

class PerformanceQueryServiceTest {

    private static final UUID USER = UUID.randomUUID();
    /** Already 16 December in Auckland. */
    private static final Instant NOW = Instant.parse("2026-12-15T12:00:00Z");

    private final PerformanceReadPort reads = mock(PerformanceReadPort.class);
    private final PerformanceScoreConfigRepository configs = mock(PerformanceScoreConfigRepository.class);
    private final CurrentUserQueryService users = mock(CurrentUserQueryService.class);
    private final PerformanceQueryService service =
            new PerformanceQueryService(new PerformanceMeter(reads), configs, users, new PerformanceAccess(reads),
                    Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void setUp() {
        zone("UTC");
        when(configs.findByActiveTrue()).thenReturn(Optional.empty());
    }

    @Test
    void shouldGiveTheFiguresWithoutAScoreUntilWeightsArePublished() {
        PerformanceView view = performance("2026-11-01", "2026-11-30");

        assertThat(view.score()).isNull();
        assertThat(view.resolution().resolutions()).isZero();
        assertThat(view.sla().compliancePct()).isNull();
    }

    @Test
    void shouldCoverTheRunningMonthOfTheUserByDefault() {
        zone("Pacific/Auckland");

        PerformanceView view = performance(null, null);

        assertThat(view.from()).isEqualTo("2026-12-01");
        assertThat(view.to()).isEqualTo("2026-12-16");
        assertThat(view.timeZone()).isEqualTo("Pacific/Auckland");
        verify(reads).resolvedCycles(any(), eq(Instant.parse("2026-11-30T11:00:00Z")),
                eq(Instant.parse("2026-12-16T11:00:00Z")));
    }

    @Test
    void shouldLeaveOutTheDaysStillToCome() {
        assertThat(performance("2026-12-01", "2026-12-31").to()).isEqualTo("2026-12-15");
        assertThat(performance("2027-01-01", "2027-01-31").to()).isEqualTo("2027-01-31");
    }

    @Test
    void shouldRejectPeriodsThatEndBeforeTheyStartOrAreTooLong() {
        assertThatThrownBy(() -> performance("2026-12-02", "2026-12-01"))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(() -> performance("2021-01-01", "2026-01-01"))
                .isInstanceOf(DomainRuleViolationException.class).hasMessageContaining("5 years");
        assertThat(performance("2021-01-01", "2025-12-31").from()).isEqualTo("2021-01-01");
    }

    @Test
    void shouldReadInAReadOnlyTransaction() {
        assertThat(PerformanceQueryService.class.getAnnotation(Transactional.class).readOnly()).isTrue();
        assertThat(ScoreConfigQueryService.class.getAnnotation(Transactional.class).readOnly()).isTrue();
    }

    private PerformanceView performance(String from, String to) {
        return service.performance(new PerformanceQuery(USER, from == null ? null : LocalDate.parse(from),
                to == null ? null : LocalDate.parse(to), null, null, null, null));
    }

    private void zone(String zone) {
        when(users.currentUser(USER)).thenReturn(new CurrentUserView(USER, "user", "User", "OWNER", zone, false));
    }
}
