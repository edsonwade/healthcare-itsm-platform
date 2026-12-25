package com.itsupport.commandcenter.analytics.application;

import com.itsupport.commandcenter.analytics.application.PerformanceView.Score;
import com.itsupport.commandcenter.analytics.application.PerformanceView.ScorePart;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort.TicketFilter;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfig;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfigRepository;
import com.itsupport.commandcenter.analytics.domain.PerformanceSnapshot;
import com.itsupport.commandcenter.analytics.domain.PerformanceSnapshotRepository;
import com.itsupport.commandcenter.analytics.domain.ScoreComponent;
import com.itsupport.commandcenter.analytics.domain.SnapshotFigures;
import com.itsupport.commandcenter.analytics.domain.SnapshotPeriodType;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** {@code ComputeSnapshot} (APPLICATION_ARCHITECTURE.md): one closed period, in its own transaction. */
@Service
@Transactional
public class PerformanceSnapshotWriter {

    private final PerformanceMeter meter;
    private final PerformanceScoreConfigRepository configs;
    private final PerformanceSnapshotRepository snapshots;
    private final SnapshotCalendar calendar;
    private final UuidGenerator ids;
    private final Clock clock;

    PerformanceSnapshotWriter(PerformanceMeter meter, PerformanceScoreConfigRepository configs,
            PerformanceSnapshotRepository snapshots, SnapshotCalendar calendar, UuidGenerator ids, Clock clock) {
        this.meter = meter;
        this.configs = configs;
        this.snapshots = snapshots;
        this.calendar = calendar;
        this.ids = ids;
        this.clock = clock;
    }

    /**
     * Stores the period with the weights in force. The caller has checked that it is over and has no
     * snapshot; {@code uk_perf_snap_period} refuses a second one.
     *
     * @param analystId {@code null} for all analysts together
     * @return {@code false} when the period has no score: no weights published or nothing to measure
     */
    public boolean write(SnapshotPeriodType type, LocalDate start, UUID analystId) {
        Optional<PerformanceScoreConfig> config = configs.findByActiveTrue();
        if (config.isEmpty()) {
            return false;
        }
        PerformanceView view = meter.measure(new TicketFilter(null, analystId, null, null), type.periodFrom(start),
                calendar.zone(), config.get());
        Score score = view.score();
        if (score.overall() == null) {
            return false;
        }
        snapshots.saveAndFlush(PerformanceSnapshot.create(ids.next(), analystId, config.get().getId(), type, start,
                figures(view), score.overall(), components(score), clock.instant()));
        return true;
    }

    private static SnapshotFigures figures(PerformanceView view) {
        return new SnapshotFigures(Math.toIntExact(view.resolution().resolutions()),
                Math.toIntExact(view.quality().reopenedTickets()), Math.toIntExact(view.sla().breaches()),
                view.sla().compliancePct(), view.quality().firstTimeResolutionPct(), view.quality().reopenedPct(),
                view.resolution().averageSeconds(), view.resolution().medianSeconds());
    }

    private static Map<ScoreComponent, BigDecimal> components(Score score) {
        Map<ScoreComponent, BigDecimal> values = new EnumMap<>(ScoreComponent.class);
        for (ScorePart part : score.breakdown()) {
            values.put(ScoreComponent.valueOf(part.component()), part.value());
        }
        return values;
    }
}
