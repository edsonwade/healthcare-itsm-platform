package com.itsupport.commandcenter.analytics.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.itsupport.commandcenter.analytics.application.PerformanceTrendView.Directions;
import com.itsupport.commandcenter.analytics.application.PerformanceTrendView.Point;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort;
import com.itsupport.commandcenter.analytics.application.query.TrendQuery;
import com.itsupport.commandcenter.analytics.application.query.TrendQuery.PeriodLength;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfig;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfigRepository;
import com.itsupport.commandcenter.analytics.domain.PerformanceSnapshot;
import com.itsupport.commandcenter.analytics.domain.PerformanceSnapshotRepository;
import com.itsupport.commandcenter.analytics.domain.PriorityWeights;
import com.itsupport.commandcenter.analytics.domain.ScoreComponent;
import com.itsupport.commandcenter.analytics.domain.ScoreWeights;
import com.itsupport.commandcenter.analytics.domain.SnapshotFigures;
import com.itsupport.commandcenter.analytics.domain.SnapshotPeriodType;
import com.itsupport.commandcenter.identity.application.CurrentUserQueryService;
import com.itsupport.commandcenter.identity.application.CurrentUserView;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PerformanceTrendQueryServiceTest {

    private static final UUID USER = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");

    private final PerformanceSnapshotRepository snapshots = mock(PerformanceSnapshotRepository.class);
    private final PerformanceScoreConfigRepository configs = mock(PerformanceScoreConfigRepository.class);
    private final CurrentUserQueryService users = mock(CurrentUserQueryService.class);
    private final PerformanceTrendQueryService service = new PerformanceTrendQueryService(snapshots, configs, users,
            new PerformanceAccess(mock(PerformanceReadPort.class)),
            new SnapshotCalendar(ZoneOffset.UTC, Clock.fixed(NOW, ZoneOffset.UTC)));
    private final PerformanceScoreConfig config = PerformanceScoreConfig.create(UUID.randomUUID(), 7,
            new ScoreWeights(BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                    new PriorityWeights(5, 4, 3, 2, 1)), NOW);

    @BeforeEach
    void setUp() {
        when(users.currentUser(USER)).thenReturn(new CurrentUserView(USER, "user", "User", "OWNER", "UTC", false));
        when(configs.findAllById(any())).thenReturn(List.of(config));
    }

    @Test
    void shouldCoverTheLastTwelveClosedPeriodsByDefault() {
        PerformanceTrendView months = trends(null, null, null);
        assertThat(months.period()).isEqualTo("MONTH");
        assertThat(months.from()).isEqualTo("2025-12-01");
        assertThat(months.to()).isEqualTo("2026-11-30");
        assertThat(months.points()).isEmpty();
        assertThat(months.directions())
                .isEqualTo(new Directions("UNKNOWN", "UNKNOWN", "UNKNOWN", "UNKNOWN", "UNKNOWN"));

        trends(PeriodLength.WEEK, null, null);
        verify(snapshots).find(SnapshotPeriodType.WEEK, null, LocalDate.parse("2026-09-21"),
                LocalDate.parse("2026-12-07"));
    }

    @Test
    void shouldFallWhenBreachesPileUp() {
        stored(snapshot("2026-08-01", "90", "100", 600L), snapshot("2026-09-01", "70", "60", 900L),
                snapshot("2026-11-01", "40", "0", 4000L));

        PerformanceTrendView view = trends(PeriodLength.MONTH, "2026-08-15", "2026-11-15");

        assertThat(view.directions()).isEqualTo(new Directions("FALLING", "FALLING", "FALLING", "RISING", "STABLE"));
        assertThat(view.points()).extracting(Point::from).containsExactly(LocalDate.parse("2026-08-01"),
                LocalDate.parse("2026-09-01"), LocalDate.parse("2026-11-01"));
        Point last = view.points().getLast();
        assertThat(last.to()).isEqualTo("2026-11-30");
        assertThat(last.configVersion()).isEqualTo(7);
        assertThat(last.components().sla()).isEqualByComparingTo("0");
        assertThat(last.components().workload()).isNull();
    }

    @Test
    void shouldRejectRangesThatEndBeforeTheyStartOrAreTooLong() {
        assertThatThrownBy(() -> trends(PeriodLength.MONTH, "2026-12-01", "2026-11-30"))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(() -> trends(PeriodLength.MONTH, "2021-01-01", "2026-01-01"))
                .isInstanceOf(DomainRuleViolationException.class).hasMessageContaining("5 years");
        assertThat(trends(PeriodLength.MONTH, "2021-01-01", "2025-12-31").from()).isEqualTo("2021-01-01");
    }

    private void stored(PerformanceSnapshot... found) {
        when(snapshots.find(any(), any(), any(), any())).thenReturn(List.of(found));
    }

    private PerformanceSnapshot snapshot(String start, String score, String sla, Long median) {
        return PerformanceSnapshot.create(UUID.randomUUID(), null, config.getId(), SnapshotPeriodType.MONTH,
                LocalDate.parse(start), new SnapshotFigures(3, 0, 1, new BigDecimal(sla), null, BigDecimal.ZERO, median,
                        median), new BigDecimal(score), Map.of(ScoreComponent.SLA, new BigDecimal(sla)), NOW);
    }

    private PerformanceTrendView trends(PeriodLength length, String from, String to) {
        return service.trends(new TrendQuery(USER, length, from == null ? null : LocalDate.parse(from),
                to == null ? null : LocalDate.parse(to), null));
    }
}
