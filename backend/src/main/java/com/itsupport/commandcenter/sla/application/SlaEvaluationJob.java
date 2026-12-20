package com.itsupport.commandcenter.sla.application;

import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * One pass of the SLA evaluation scheduler (BACKEND_ARCHITECTURE.md §8): re-evaluates every open
 * cycle at the current time, each in its own transaction, so one failing cycle neither blocks nor
 * rolls back the others. {@link SlaStateChanged} is published only for cycles whose state changed.
 */
@Service
public class SlaEvaluationJob {

    private static final Logger LOG = LoggerFactory.getLogger(SlaEvaluationJob.class);

    private final SlaQueryService queries;
    private final SlaTrackingCommandService commands;

    public SlaEvaluationJob(SlaQueryService queries, SlaTrackingCommandService commands) {
        this.queries = queries;
        this.commands = commands;
    }

    /** Evaluates the open cycles once. */
    public Result runOnce() {
        int evaluated = 0;
        int changed = 0;
        int failed = 0;
        for (UUID id : queries.openTrackingIds()) {
            try {
                if (commands.evaluate(id).changed()) {
                    changed++;
                }
                evaluated++;
            } catch (RuntimeException failure) {
                failed++;
                LOG.error("SLA evaluation of tracking {} failed", id, failure);
            }
        }
        if (changed > 0 || failed > 0) {
            LOG.info("SLA evaluation: {} open cycles evaluated, {} state changes, {} failures", evaluated, changed,
                    failed);
        }
        return new Result(evaluated, changed, failed);
    }

    /** Outcome of one pass. */
    public record Result(int evaluated, int changed, int failed) {
    }
}
