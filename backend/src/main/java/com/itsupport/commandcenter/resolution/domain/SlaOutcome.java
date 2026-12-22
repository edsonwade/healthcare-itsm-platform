package com.itsupport.commandcenter.resolution.domain;

/** The SLA result a resolution keeps for its cycle ({@code ck_resolutions_outcome}). */
public enum SlaOutcome {
    RESOLVED_WITHIN_SLA,
    RESOLVED_OUTSIDE_SLA,
    /** No SLA policy applied to the cycle, or the cycle had no SLA clock. */
    NOT_CONFIGURED
}
