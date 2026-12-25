package com.itsupport.commandcenter.analytics.application;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/** Runs the snapshot job on demand (owner only), for instance right after publishing the first weights. */
@Service
@PreAuthorize("hasRole('OWNER')")
public class SnapshotCommandService {

    private final PerformanceSnapshotJob job;

    public SnapshotCommandService(PerformanceSnapshotJob job) {
        this.job = job;
    }

    /** Not transactional: the job gives each snapshot its own transaction. */
    public PerformanceSnapshotJob.Result addMissing() {
        return job.runOnce();
    }
}
