package com.itsupport.commandcenter.sla.domain;

/**
 * How an SLA policy counts time (SLA_ARCHITECTURE.md §2). Stored by name in
 * {@code sla_policies.timing_mode} ({@code ck_sla_policies_timing_mode}).
 */
public enum SlaTimingMode {
    /** Every elapsed second counts. */
    CALENDAR,
    /** Only seconds inside the working windows of the policy's business calendar count. */
    BUSINESS
}
