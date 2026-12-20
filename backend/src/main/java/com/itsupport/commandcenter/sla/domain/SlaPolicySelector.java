package com.itsupport.commandcenter.sla.domain;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Picks the policy version that governs a cycle starting at a given instant. Only versions active
 * and already in effect count; none means NOT_CONFIGURED (no default is ever invented).
 *
 * <p>A priority can have one active version per calendar ({@code uk_sla_policies_active}). When
 * several are in effect, the choice is deterministic: the version on the default business calendar,
 * then the version without a calendar, then the most recent {@code effective_from}, then the
 * lowest id.
 */
public final class SlaPolicySelector {

    private SlaPolicySelector() {
    }

    /**
     * @param candidates        policy versions of the cycle's priority
     * @param cycleStart        start of the cycle
     * @param defaultCalendarId the default business calendar, {@code null} when there is none
     */
    public static Optional<SlaPolicy> select(List<SlaPolicy> candidates, Instant cycleStart, UUID defaultCalendarId) {
        Objects.requireNonNull(candidates, "candidates");
        Objects.requireNonNull(cycleStart, "cycleStart");
        Comparator<SlaPolicy> preference = Comparator
                .comparing((SlaPolicy p) -> rank(p, defaultCalendarId))
                .thenComparing(SlaPolicy::getEffectiveFrom, Comparator.reverseOrder())
                .thenComparing(SlaPolicy::getId);
        return candidates.stream().filter(p -> p.isEffectiveAt(cycleStart)).min(preference);
    }

    private static int rank(SlaPolicy policy, UUID defaultCalendarId) {
        if (policy.getCalendarId() != null && policy.getCalendarId().equals(defaultCalendarId)) {
            return 0;
        }
        return policy.getCalendarId() == null ? 1 : 2;
    }
}
