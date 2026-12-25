package com.itsupport.commandcenter.analytics.infrastructure;

import com.itsupport.commandcenter.analytics.application.PerformanceSnapshotJob;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs {@link PerformanceSnapshotJob} every night, at {@code app.analytics.snapshot-cron} (02:30 by
 * default) in {@code app.analytics.snapshot-zone}, and once shortly after start-up for the nights the
 * application was off. Not started under the {@code test} profile, like the SLA scheduler.
 */
@Component
@Profile("!test")
public class PerformanceSnapshotScheduler {

    private final PerformanceSnapshotJob job;

    public PerformanceSnapshotScheduler(PerformanceSnapshotJob job) {
        this.job = job;
    }

    @Scheduled(cron = "${app.analytics.snapshot-cron:0 30 2 * * *}", zone = "${app.analytics.snapshot-zone:UTC}")
    @Scheduled(initialDelayString = "${app.analytics.snapshot-startup-delay:PT2M}")
    public void addMissingSnapshots() {
        job.runOnce();
    }
}
