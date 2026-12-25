package com.itsupport.commandcenter.analytics.application;

import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfigRepository;
import com.itsupport.commandcenter.analytics.domain.PerformanceSnapshot;
import com.itsupport.commandcenter.analytics.domain.PerformanceSnapshotRepository;
import com.itsupport.commandcenter.analytics.domain.SnapshotPeriodType;
import com.itsupport.commandcenter.sla.application.SlaEvaluationJob;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Adds the missing snapshots of the closed weeks and months (SYSTEM_ARCHITECTURE.md §4), for all
 * analysts together and for each one. A period that has a snapshot is never computed again, so new
 * weights only count from the next period on (ADR-016). Looking back also makes up for runs missed
 * while the application was off, with the weights in force now.
 */
@Service
public class PerformanceSnapshotJob {

    /** Closed weeks, and closed months, looked at. */
    static final int LOOK_BACK = 12;

    private static final Logger LOG = LoggerFactory.getLogger(PerformanceSnapshotJob.class);

    private final PerformanceSnapshotWriter writer;
    private final PerformanceSnapshotRepository snapshots;
    private final PerformanceScoreConfigRepository configs;
    private final PerformanceReadPort reads;
    private final SnapshotCalendar calendar;
    private final SlaEvaluationJob slaEvaluation;

    PerformanceSnapshotJob(PerformanceSnapshotWriter writer, PerformanceSnapshotRepository snapshots,
            PerformanceScoreConfigRepository configs, PerformanceReadPort reads, SnapshotCalendar calendar,
            SlaEvaluationJob slaEvaluation) {
        this.writer = writer;
        this.snapshots = snapshots;
        this.configs = configs;
        this.reads = reads;
        this.calendar = calendar;
        this.slaEvaluation = slaEvaluation;
    }

    /** Each snapshot has its own transaction: one that fails does not stop the others. */
    public Result runOnce() {
        if (configs.findByActiveTrue().isEmpty()) {
            LOG.debug("No performance snapshots: no score weights are published");
            return new Result(0, 0);
        }
        // A breach nobody has recorded yet would be missing from the snapshot for good.
        slaEvaluation.runOnce();

        List<UUID> subjects = new ArrayList<>();
        subjects.add(null);
        subjects.addAll(reads.analystIds());
        int created = 0;
        int failed = 0;
        for (SnapshotPeriodType type : SnapshotPeriodType.values()) {
            LocalDate last = calendar.lastClosed(type);
            LocalDate first = type.plus(last, 1 - LOOK_BACK);
            for (UUID analystId : subjects) {
                Set<LocalDate> present = snapshots.find(type, analystId, first, last).stream()
                        .map(PerformanceSnapshot::getPeriodStart).collect(Collectors.toSet());
                for (LocalDate start = first; !start.isAfter(last); start = type.plus(start, 1)) {
                    if (present.contains(start)) {
                        continue;
                    }
                    try {
                        if (writer.write(type, start, analystId)) {
                            created++;
                        }
                    } catch (DataIntegrityViolationException concurrent) {
                        LOG.warn("Snapshot {} {} of analyst {} was not added; another run may have added it", type,
                                start, analystId);
                        failed++;
                    } catch (RuntimeException failure) {
                        LOG.error("Snapshot {} {} of analyst {} failed", type, start, analystId, failure);
                        failed++;
                    }
                }
            }
        }
        if (created > 0 || failed > 0) {
            LOG.info("Performance snapshots: {} added, {} failures", created, failed);
        }
        return new Result(created, failed);
    }

    /**
     * Outcome of one run.
     *
     * @param failed periods left without a snapshot by an error; the next run tries them again
     */
    public record Result(int created, int failed) {
    }
}
