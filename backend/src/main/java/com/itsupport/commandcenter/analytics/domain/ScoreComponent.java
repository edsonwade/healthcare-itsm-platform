package com.itsupport.commandcenter.analytics.domain;

/** The parts of the performance score (SLA_ARCHITECTURE.md §9), in the order they are shown. */
public enum ScoreComponent {
    /** SLA compliance, weighted by priority. */
    SLA,
    /** Resolution time against the SLA target. */
    RESOLUTION,
    /** 100 minus the share of tickets that were reopened. */
    QUALITY,
    /** First-time resolution rate. */
    EFFECTIVENESS,
    /** Resolved volume against the earlier periods. */
    WORKLOAD
}
