package com.itsupport.commandcenter.analytics.application;

import com.itsupport.commandcenter.analytics.application.PerformanceView.Score;
import com.itsupport.commandcenter.analytics.application.PerformanceView.ScorePart;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort.OpenTickets;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort.ResolvedCycle;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort.TicketFilter;
import com.itsupport.commandcenter.analytics.application.query.PerformanceQuery;
import com.itsupport.commandcenter.analytics.domain.PerformancePeriod;
import com.itsupport.commandcenter.analytics.domain.PerformanceScore;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfig;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfigRepository;
import com.itsupport.commandcenter.analytics.domain.ScoreCalculator;
import com.itsupport.commandcenter.analytics.domain.ScoreInputs;
import com.itsupport.commandcenter.identity.application.CurrentUserQueryService;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code GetPerformance} (APPLICATION_ARCHITECTURE.md): the figures of Doc §3.11 for a period and the
 * explainable score of ADR-016, computed with the weights in force.
 *
 * <p>What happened after the period does not change its figures: a breach or a reopening counts in the
 * period it happened in. Only the open tickets of the workload and SLA sections describe this moment.
 */
@Service
@Transactional(readOnly = true)
public class PerformanceQueryService {

    /** Earlier periods whose average is the workload baseline. */
    static final int BASELINE_PERIODS = 4;
    static final int MAX_YEARS = 5;

    private final PerformanceReadPort reads;
    private final PerformanceScoreConfigRepository configs;
    private final CurrentUserQueryService currentUsers;
    private final Clock clock;

    public PerformanceQueryService(PerformanceReadPort reads, PerformanceScoreConfigRepository configs,
            CurrentUserQueryService currentUsers, Clock clock) {
        this.reads = reads;
        this.configs = configs;
        this.currentUsers = currentUsers;
        this.clock = clock;
    }

    public PerformanceView performance(PerformanceQuery query) {
        ZoneId zone = zoneOf(query.userId());
        PerformancePeriod period = period(query, LocalDate.ofInstant(clock.instant(), zone));
        TicketFilter filter = new TicketFilter(query.priorities(), query.analystId(), query.categoryId(),
                query.resolutionStatus());
        Instant start = period.startsAt(zone);
        Instant end = period.endsAt(zone);

        List<ResolvedCycle> cycles = reads.resolvedCycles(filter, start, end);
        Map<String, Long> breaches = reads.breaches(filter, start, end);
        Set<UUID> reopened = reads.reopenedTickets(filter, start, end);
        List<OpenTickets> open = reads.openTickets(filter);

        Score score = configs.findByActiveTrue()
                .map(config -> score(config, PerformanceCalculator.scoreInputs(cycles, breaches, reopened,
                        baseline(filter, period, zone), end)))
                .orElse(null);
        return new PerformanceView(period.from(), period.to(), zone.getId(),
                PerformanceCalculator.resolution(cycles),
                PerformanceCalculator.sla(cycles, breaches, open),
                PerformanceCalculator.quality(cycles, reopened, reads.receivedSubjects(filter, start, end), end),
                PerformanceCalculator.workload(open, cycles, period, zone),
                score);
    }

    /** The days still to come are left out, so a running month is compared with as many earlier days. */
    private static PerformancePeriod period(PerformanceQuery query, LocalDate today) {
        LocalDate to = query.to() == null ? today : query.to();
        LocalDate from = query.from() == null ? to.withDayOfMonth(1) : query.from();
        if (from.isAfter(to)) {
            throw new DomainRuleViolationException("The start date must be on or before the end date.");
        }
        if (!to.isBefore(from.plusYears(MAX_YEARS))) {
            throw new DomainRuleViolationException("The period must not be longer than " + MAX_YEARS + " years.");
        }
        return new PerformancePeriod(from, to.isAfter(today) && !from.isAfter(today) ? today : to);
    }

    private BigDecimal baseline(TicketFilter filter, PerformancePeriod period, ZoneId zone) {
        return ScoreCalculator.baseline(period.previous(BASELINE_PERIODS).stream()
                .map(earlier -> reads.countResolvedCycles(filter, earlier.startsAt(zone), earlier.endsAt(zone)))
                .toList());
    }

    private static Score score(PerformanceScoreConfig config, ScoreInputs inputs) {
        PerformanceScore score = ScoreCalculator.score(inputs, config.weights());
        return new Score(config.getConfigVersion(), score.overall(), score.parts().stream()
                .map(part -> new ScorePart(part.component().name(), part.weight(), part.value(), part.contribution()))
                .toList());
    }

    private ZoneId zoneOf(UUID userId) {
        try {
            return ZoneId.of(currentUsers.currentUser(userId).timeZone());
        } catch (DateTimeException invalidZone) {
            return ZoneOffset.UTC;
        }
    }
}
