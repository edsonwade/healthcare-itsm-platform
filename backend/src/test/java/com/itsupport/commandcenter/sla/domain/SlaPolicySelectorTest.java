package com.itsupport.commandcenter.sla.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TASK-026: which policy version governs a cycle starting at a given instant. */
class SlaPolicySelectorTest {

    private static final UUID PRIORITY = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-12-21T09:00:00Z");

    private static SlaPolicy policy(UUID calendar, Instant effectiveFrom) {
        SlaTimingMode mode = calendar == null ? SlaTimingMode.CALENDAR : SlaTimingMode.BUSINESS;
        return SlaPolicy.create(UUID.randomUUID(), new SlaPolicyTerms(PRIORITY, calendar, mode, null, 3600, false, 50, 90,
                List.of()), effectiveFrom);
    }

    @Test
    void shouldFindNothingWithoutAPolicyInEffect() {
        SlaPolicy future = policy(null, T0.plusSeconds(60));
        SlaPolicy retired = policy(null, T0.minusSeconds(60));
        retired.deactivate();

        assertThat(SlaPolicySelector.select(List.of(), T0, null)).isEmpty();
        assertThat(SlaPolicySelector.select(List.of(future, retired), T0, null)).isEmpty();
    }

    @Test
    void shouldPreferTheDefaultCalendarThenNoCalendarThenAnyOther() {
        UUID defaultCalendar = UUID.randomUUID();
        SlaPolicy other = policy(UUID.randomUUID(), T0);
        SlaPolicy noCalendar = policy(null, T0);
        SlaPolicy onDefault = policy(defaultCalendar, T0);

        assertThat(SlaPolicySelector.select(List.of(other, noCalendar, onDefault), T0, defaultCalendar))
                .contains(onDefault);
        assertThat(SlaPolicySelector.select(List.of(other, noCalendar), T0, defaultCalendar)).contains(noCalendar);
        assertThat(SlaPolicySelector.select(List.of(other), T0, null)).contains(other);
    }

    @Test
    void shouldBreakTiesByMostRecentStartThenId() {
        SlaPolicy older = policy(UUID.randomUUID(), T0.minusSeconds(120));
        SlaPolicy newer = policy(UUID.randomUUID(), T0.minusSeconds(60));
        assertThat(SlaPolicySelector.select(List.of(older, newer), T0, null)).contains(newer);

        SlaPolicy a = policy(UUID.randomUUID(), T0);
        SlaPolicy b = policy(UUID.randomUUID(), T0);
        SlaPolicy lowest = a.getId().compareTo(b.getId()) < 0 ? a : b;
        assertThat(SlaPolicySelector.select(List.of(a, b), T0, null)).contains(lowest);
        assertThat(SlaPolicySelector.select(List.of(b, a), T0, null)).contains(lowest);
    }
}
