package com.itsupport.commandcenter.analytics.application;

import com.itsupport.commandcenter.analytics.application.PerformanceTrendView.Components;
import com.itsupport.commandcenter.analytics.application.PerformanceTrendView.Directions;
import com.itsupport.commandcenter.analytics.application.PerformanceTrendView.Point;
import com.itsupport.commandcenter.analytics.application.query.TrendQuery;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfig;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfigRepository;
import com.itsupport.commandcenter.analytics.domain.PerformanceSnapshot;
import com.itsupport.commandcenter.analytics.domain.PerformanceSnapshotRepository;
import com.itsupport.commandcenter.analytics.domain.PerformanceTrend;
import com.itsupport.commandcenter.analytics.domain.ScoreComponent;
import com.itsupport.commandcenter.analytics.domain.SnapshotFigures;
import com.itsupport.commandcenter.analytics.domain.SnapshotPeriodType;
import com.itsupport.commandcenter.identity.application.CurrentUserQueryService;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code GetTrends} (APPLICATION_ARCHITECTURE.md): the stored snapshots of a range of weeks or months.
 * Nothing is computed again, so a trend read twice is the same (ADR-016).
 */
@Service
@Transactional(readOnly = true)
public class PerformanceTrendQueryService {

    static final int DEFAULT_PERIODS = 12;

    private final PerformanceSnapshotRepository snapshots;
    private final PerformanceScoreConfigRepository configs;
    private final CurrentUserQueryService currentUsers;
    private final PerformanceAccess access;
    private final SnapshotCalendar calendar;

    PerformanceTrendQueryService(PerformanceSnapshotRepository snapshots, PerformanceScoreConfigRepository configs,
            CurrentUserQueryService currentUsers, PerformanceAccess access, SnapshotCalendar calendar) {
        this.snapshots = snapshots;
        this.configs = configs;
        this.currentUsers = currentUsers;
        this.access = access;
        this.calendar = calendar;
    }

    public PerformanceTrendView trends(TrendQuery query) {
        UUID analystId = access.analystFor(currentUsers.currentUser(query.userId()), query.analystId());
        SnapshotPeriodType type = query.length() == null ? SnapshotPeriodType.MONTH
                : SnapshotPeriodType.valueOf(query.length().name());
        LocalDate last = query.to() == null ? calendar.lastClosed(type) : type.startOf(query.to());
        LocalDate first = query.from() == null ? type.plus(last, 1 - DEFAULT_PERIODS) : type.startOf(query.from());
        if (first.isAfter(last)) {
            throw new DomainRuleViolationException("The start date must be on or before the end date.");
        }
        if (!last.isBefore(first.plusYears(PerformanceQueryService.MAX_YEARS))) {
            throw new DomainRuleViolationException("The period must not be longer than "
                    + PerformanceQueryService.MAX_YEARS + " years.");
        }

        Map<LocalDate, PerformanceSnapshot> found = snapshots.find(type, analystId, first, last).stream()
                .collect(Collectors.toMap(PerformanceSnapshot::getPeriodStart, Function.identity()));
        // A period without a snapshot keeps its place, so a gap does not steepen the trend.
        List<PerformanceSnapshot> series = new ArrayList<>();
        for (LocalDate start = first; !start.isAfter(last); start = type.plus(start, 1)) {
            series.add(found.get(start));
        }
        return new PerformanceTrendView(type.name(), first, type.periodFrom(last).to(), calendar.zone().getId(),
                analystId, directions(series), points(series));
    }

    private static Directions directions(List<PerformanceSnapshot> series) {
        return new Directions(
                direction(series, PerformanceSnapshot::getOverallScore),
                direction(series, snapshot -> snapshot.figures().slaCompliancePct()),
                direction(series, snapshot -> snapshot.component(ScoreComponent.SLA)),
                direction(series, snapshot -> snapshot.figures().medianSeconds() == null ? null
                        : BigDecimal.valueOf(snapshot.figures().medianSeconds())),
                direction(series, snapshot -> snapshot.figures().reopenedPct()));
    }

    private static String direction(List<PerformanceSnapshot> series,
            Function<PerformanceSnapshot, BigDecimal> figure) {
        List<BigDecimal> values = new ArrayList<>(series.size());
        series.forEach(snapshot -> values.add(snapshot == null ? null : figure.apply(snapshot)));
        return PerformanceTrend.of(values).name();
    }

    private List<Point> points(List<PerformanceSnapshot> series) {
        List<PerformanceSnapshot> present = series.stream().filter(snapshot -> snapshot != null).toList();
        Map<UUID, Integer> versions = configs.findAllById(
                        present.stream().map(PerformanceSnapshot::getScoreConfigId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(PerformanceScoreConfig::getId,
                        PerformanceScoreConfig::getConfigVersion));
        return present.stream().map(snapshot -> point(snapshot, versions.get(snapshot.getScoreConfigId()))).toList();
    }

    private static Point point(PerformanceSnapshot snapshot, int configVersion) {
        SnapshotFigures figures = snapshot.figures();
        return new Point(snapshot.getPeriodStart(), snapshot.getPeriodEnd().minusDays(1), configVersion,
                snapshot.getOverallScore(),
                new Components(snapshot.component(ScoreComponent.SLA), snapshot.component(ScoreComponent.RESOLUTION),
                        snapshot.component(ScoreComponent.QUALITY), snapshot.component(ScoreComponent.EFFECTIVENESS),
                        snapshot.component(ScoreComponent.WORKLOAD)),
                figures.resolved(), figures.reopened(), figures.breached(), figures.slaCompliancePct(),
                figures.firstTimeResolutionPct(), figures.reopenedPct(), figures.averageSeconds(),
                figures.medianSeconds(), snapshot.getComputedAt());
    }
}
