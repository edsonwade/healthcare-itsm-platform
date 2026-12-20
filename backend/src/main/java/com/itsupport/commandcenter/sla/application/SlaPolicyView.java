package com.itsupport.commandcenter.sla.application;

import com.itsupport.commandcenter.sla.domain.SlaPolicy;
import com.itsupport.commandcenter.sla.domain.SlaPolicyTerms;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One SLA policy version, as read by the API and other modules. */
public record SlaPolicyView(UUID id, UUID priorityId, UUID calendarId, String timingMode, Long targetResponseSeconds,
        long targetResolutionSeconds, boolean waitingPausesClock, int warningPct, int criticalPct,
        List<Integer> escalationThresholds, Instant effectiveFrom, boolean active, Long version) {

    static SlaPolicyView of(SlaPolicy policy) {
        SlaPolicyTerms terms = policy.terms();
        return new SlaPolicyView(policy.getId(), terms.priorityId(), terms.calendarId(), terms.timingMode().name(),
                terms.targetResponseSeconds(), terms.targetResolutionSeconds(), terms.waitingPausesClock(),
                terms.warningPct(), terms.criticalPct(), terms.escalationThresholds(), policy.getEffectiveFrom(),
                policy.isActive(), policy.getVersion());
    }
}
