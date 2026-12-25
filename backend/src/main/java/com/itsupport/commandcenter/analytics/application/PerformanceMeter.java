package com.itsupport.commandcenter.analytics.application;

import com.itsupport.commandcenter.analytics.application.PerformanceView.Score;
import com.itsupport.commandcenter.analytics.application.PerformanceView.ScorePart;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort.OpenTickets;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort.ResolvedCycle;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort.TicketFilter;
import com.itsupport.commandcenter.analytics.domain.PerformancePeriod;
import com.itsupport.commandcenter.analytics.domain.PerformanceScore;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfig;
import com.itsupport.commandcenter.analytics.domain.ScoreCalculator;
import com.itsupport.commandcenter.analytics.domain.ScoreInputs;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Measures one period: the same figures and score whether they are shown live or kept in a snapshot.
 *
 * <p>What happened after the period does not change its figures: a breach or a reopening counts in the
 * period it happened in. Only the open tickets of the workload and SLA sections describe this moment.
 */
@Component
class PerformanceMeter {

    /** Earlier periods whose average is the workload baseline. */
    static final int BASELINE_PERIODS = 4;

    private final PerformanceReadPort reads;

    PerformanceMeter(PerformanceReadPort reads) {
        this.reads = reads;
    }

    /** @param config weights of the score, {@code null} for no score */
    PerformanceView measure(TicketFilter filter, PerformancePeriod period, ZoneId zone,
            PerformanceScoreConfig config) {
        Instant start = period.startsAt(zone);
        Instant end = period.endsAt(zone);

        List<ResolvedCycle> cycles = reads.resolvedCycles(filter, start, end);
        Map<String, Long> breaches = reads.breaches(filter, start, end);
        Set<UUID> reopened = reads.reopenedTickets(filter, start, end);
        List<OpenTickets> open = reads.openTickets(filter);

        Score score = config == null ? null
                : score(config, PerformanceCalculator.scoreInputs(cycles, breaches, reopened,
                        baseline(filter, period, zone), end));
        return new PerformanceView(period.from(), period.to(), zone.getId(),
                PerformanceCalculator.resolution(cycles),
                PerformanceCalculator.sla(cycles, breaches, open),
                PerformanceCalculator.quality(cycles, reopened, reads.receivedSubjects(filter, start, end), end),
                PerformanceCalculator.workload(open, cycles, period, zone),
                score);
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
}
