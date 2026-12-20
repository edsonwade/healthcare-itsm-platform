package com.itsupport.commandcenter.sla.infrastructure;

import com.itsupport.commandcenter.sla.application.SlaEvaluationJob;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs {@link SlaEvaluationJob} every {@code app.sla.evaluation-interval} (default one minute,
 * SLA_ARCHITECTURE.md §6; BACKEND_ARCHITECTURE.md §8). Not started under the {@code test} profile:
 * a background pass on the real clock would change SLA rows other tests assert on; tests run the
 * job directly with a fixed clock.
 */
@Component
@Profile("!test")
public class SlaEvaluationScheduler {

    private final SlaEvaluationJob job;

    public SlaEvaluationScheduler(SlaEvaluationJob job) {
        this.job = job;
    }

    @Scheduled(fixedDelayString = "${app.sla.evaluation-interval:PT1M}",
            initialDelayString = "${app.sla.evaluation-interval:PT1M}")
    public void evaluateOpenCycles() {
        job.runOnce();
    }
}
