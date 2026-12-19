package com.itsupport.commandcenter.analytics.application;

import com.itsupport.commandcenter.analytics.application.DashboardReadPort.Criteria;
import com.itsupport.commandcenter.analytics.application.DashboardReadPort.ResolutionRow;
import com.itsupport.commandcenter.analytics.application.DashboardReadPort.ScoreSnapshotRow;
import com.itsupport.commandcenter.analytics.application.DashboardReadPort.SlaRiskRow;
import com.itsupport.commandcenter.analytics.application.DashboardReadPort.TicketRow;
import com.itsupport.commandcenter.analytics.application.DashboardView.Filters;
import com.itsupport.commandcenter.analytics.application.DashboardView.PerformanceScore;
import com.itsupport.commandcenter.analytics.application.DashboardView.TrendPoint;
import com.itsupport.commandcenter.analytics.application.query.DashboardQuery;
import com.itsupport.commandcenter.identity.application.CurrentUserQueryService;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code GetDashboard} (APPLICATION_ARCHITECTURE.md): every Doc §3.1 figure for the chosen period
 * and priorities. Dates are calendar days in the signed-in user's time zone; {@code to} is included.
 *
 * <p>Ticket figures count tickets received in the period; resolution figures count effective
 * resolutions (not superseded) recorded in the period. The score and trends come from the monthly
 * snapshots (ADR-016) and are empty until snapshots exist; they cover all priorities.
 */
@Service
@Transactional(readOnly = true)
public class DashboardQueryService {

    /** Months shown in the activity chart and trends when no start date is given. */
    static final int DEFAULT_MONTHS = 12;
    /** At most this many months are shown, the most recent ones. */
    static final int MAX_MONTHS = 24;

    private final DashboardReadPort reads;
    private final CurrentUserQueryService currentUsers;
    private final Clock clock;

    public DashboardQueryService(DashboardReadPort reads, CurrentUserQueryService currentUsers, Clock clock) {
        this.reads = reads;
        this.currentUsers = currentUsers;
        this.clock = clock;
    }

    public DashboardView dashboard(DashboardQuery query) {
        if (query.from() != null && query.to() != null && query.from().isAfter(query.to())) {
            throw new DomainRuleViolationException("The start date must be on or before the end date.");
        }
        ZoneId zone = zoneOf(query);
        Instant fromAt = query.from() == null ? null : query.from().atStartOfDay(zone).toInstant();
        Instant toAt = query.to() == null ? null : query.to().plusDays(1).atStartOfDay(zone).toInstant();
        Criteria criteria = new Criteria(fromAt, toAt, query.priorities());

        List<TicketRow> tickets = reads.tickets(criteria);
        List<ResolutionRow> resolutions = reads.effectiveResolutions(criteria);
        List<SlaRiskRow> risks = reads.openSlaRisks(criteria);

        YearMonth last = YearMonth.from(query.to() != null ? query.to() : LocalDate.ofInstant(clock.instant(), zone));
        YearMonth first = query.from() != null ? YearMonth.from(query.from()) : last.minusMonths(DEFAULT_MONTHS - 1);
        if (first.until(last, ChronoUnit.MONTHS) >= MAX_MONTHS) {
            first = last.minusMonths(MAX_MONTHS - 1);
        }

        PerformanceScore score = reads.latestMonthlySnapshot(last.atDay(1))
                .map(s -> new PerformanceScore(s.periodStart(), s.periodEnd(), s.overallScore(), s.computedAt()))
                .orElse(null);
        List<TrendPoint> trends = first.isAfter(last)
                ? List.of()
                : reads.monthlySnapshots(first.atDay(1), last.atDay(1)).stream()
                        .map(DashboardQueryService::trendPoint)
                        .toList();

        Filters filters = new Filters(query.from(), query.to(), query.priorities().stream().sorted().toList(),
                zone.getId());
        return new DashboardView(filters,
                DashboardCalculator.ticketCounts(tickets),
                DashboardCalculator.slaSummary(risks, resolutions),
                DashboardCalculator.resolutionSummary(resolutions),
                DashboardCalculator.monthlyActivity(tickets, resolutions, first, last, zone),
                DashboardCalculator.slaRisks(risks),
                DashboardCalculator.commonProblems(tickets),
                DashboardCalculator.frequentSolutions(resolutions),
                score,
                trends);
    }

    private ZoneId zoneOf(DashboardQuery query) {
        try {
            return ZoneId.of(currentUsers.currentUser(query.userId()).timeZone());
        } catch (DateTimeException invalidZone) {
            return ZoneOffset.UTC;
        }
    }

    private static TrendPoint trendPoint(ScoreSnapshotRow s) {
        return new TrendPoint(s.periodStart(), s.overallScore(), s.slaCompliancePct(), s.avgResolutionSeconds(),
                s.resolvedCount(), s.reopenedCount());
    }
}
