package com.itsupport.commandcenter.sla.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * The targets and rules of one SLA policy version (SLA_ARCHITECTURE.md §2), as the engine reads
 * them. Every value comes from the owner's configuration: nothing here has a default.
 *
 * @param priorityId              priority the policy applies to
 * @param calendarId              business calendar; required in {@link SlaTimingMode#BUSINESS}
 * @param timingMode              calendar time or business time
 * @param targetResponseSeconds   creation to first response (first move out of NEW); {@code null} = no response target
 * @param targetResolutionSeconds cycle start to resolution
 * @param waitingPausesClock      whether time in WAITING stops consuming the target
 * @param warningPct              % of the target that turns the state to APPROACHING
 * @param criticalPct             % of the target that turns the state to CRITICAL
 * @param escalationThresholds    ascending % thresholds that emit in-app escalations (may be empty)
 */
public record SlaPolicyTerms(UUID priorityId, UUID calendarId, SlaTimingMode timingMode, Long targetResponseSeconds,
        long targetResolutionSeconds, boolean waitingPausesClock, int warningPct, int criticalPct,
        List<Integer> escalationThresholds) {

    /** Highest escalation threshold: three digits, as {@code ck_sla_policies_escalation} allows. */
    public static final int ESCALATION_MAX = 999;

    public SlaPolicyTerms {
        Objects.requireNonNull(priorityId, "priorityId");
        Objects.requireNonNull(timingMode, "timingMode");
        if (timingMode == SlaTimingMode.BUSINESS && calendarId == null) {
            throw new InvalidArgumentException("sla.policy.calendar-required");
        }
        if (targetResolutionSeconds <= 0) {
            throw new InvalidArgumentException("sla.policy.resolution-target");
        }
        if (targetResponseSeconds != null && targetResponseSeconds <= 0) {
            throw new InvalidArgumentException("sla.policy.response-target");
        }
        if (warningPct <= 0 || warningPct >= criticalPct || criticalPct > 100) {
            throw new InvalidArgumentException("sla.policy.thresholds");
        }
        escalationThresholds = escalationThresholds == null ? List.of() : List.copyOf(escalationThresholds);
        int previous = 0;
        for (int threshold : escalationThresholds) {
            if (threshold <= previous || threshold > ESCALATION_MAX) {
                throw new InvalidArgumentException("sla.policy.escalations", ESCALATION_MAX);
            }
            previous = threshold;
        }
    }
}
