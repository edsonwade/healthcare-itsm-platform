package com.itsupport.commandcenter.sla.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TASK-026: policy terms validation (mirrors the V5 checks) and immutable versions. */
class SlaPolicyTest {

    private static final UUID PRIORITY = UUID.randomUUID();
    private static final UUID CALENDAR = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-12-21T09:00:00Z");

    private static SlaPolicyTerms terms(SlaTimingMode mode, UUID calendar, Long response, long resolution, int warning,
            int critical, Integer... escalations) {
        return new SlaPolicyTerms(PRIORITY, calendar, mode, response, resolution, true, warning, critical,
                escalations == null ? null : Arrays.asList(escalations));
    }

    @Test
    void shouldKeepEveryTermOfAVersion() {
        SlaPolicyTerms terms = terms(SlaTimingMode.BUSINESS, CALENDAR, 1800L, 28_800, 60, 85, 50, 75, 100);
        SlaPolicy policy = SlaPolicy.create(UUID.randomUUID(), terms, T0);

        assertThat(policy.terms()).isEqualTo(terms);
        assertThat(policy.getPriorityId()).isEqualTo(PRIORITY);
        assertThat(policy.getCalendarId()).isEqualTo(CALENDAR);
        assertThat(policy.getTimingMode()).isEqualTo(SlaTimingMode.BUSINESS);
        assertThat(policy.getEffectiveFrom()).isEqualTo(T0);
        assertThat(policy.isActive()).isTrue();
    }

    @Test
    void shouldStoreNoEscalationsAsAnEmptyList() {
        SlaPolicy none = SlaPolicy.create(UUID.randomUUID(), terms(SlaTimingMode.CALENDAR, null, null, 60, 50, 90,
                (Integer[]) null), T0);

        assertThat(none.terms().escalationThresholds()).isEmpty();
        assertThat(none.terms().targetResponseSeconds()).isNull();
    }

    @Test
    void shouldBeInEffectOnlyWhileActiveAndFromItsStart() {
        SlaPolicy policy = SlaPolicy.create(UUID.randomUUID(), terms(SlaTimingMode.CALENDAR, null, null, 60, 50, 90), T0);

        assertThat(policy.isEffectiveAt(T0.minusSeconds(1))).isFalse();
        assertThat(policy.isEffectiveAt(T0)).isTrue();
        policy.deactivate();
        assertThat(policy.isActive()).isFalse();
        assertThat(policy.isEffectiveAt(T0.plusSeconds(60))).isFalse();
    }

    @Test
    void shouldRejectTermsTheSchemaRejects() {
        assertThatThrownBy(() -> terms(SlaTimingMode.BUSINESS, null, null, 60, 50, 90))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("business calendar");
        assertThatThrownBy(() -> terms(SlaTimingMode.CALENDAR, null, null, 0, 50, 90))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("targetResolutionSeconds");
        assertThatThrownBy(() -> terms(SlaTimingMode.CALENDAR, null, 0L, 60, 50, 90))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("targetResponseSeconds");
        assertThatThrownBy(() -> terms(SlaTimingMode.CALENDAR, null, null, 60, 0, 90))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("warningPct");
        assertThatThrownBy(() -> terms(SlaTimingMode.CALENDAR, null, null, 60, 90, 90))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("warningPct");
        assertThatThrownBy(() -> terms(SlaTimingMode.CALENDAR, null, null, 60, 50, 101))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("criticalPct");
        assertThatThrownBy(() -> terms(SlaTimingMode.CALENDAR, null, null, 60, 50, 90, 75, 50))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ascending");
        assertThatThrownBy(() -> terms(SlaTimingMode.CALENDAR, null, null, 60, 50, 90, 50, 50))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ascending");
        assertThatThrownBy(() -> terms(SlaTimingMode.CALENDAR, null, null, 60, 50, 90, 0))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ascending");
        assertThatThrownBy(() -> terms(SlaTimingMode.CALENDAR, null, null, 60, 50, 90, 1000))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("999");
        assertThatThrownBy(() -> new SlaPolicyTerms(null, null, SlaTimingMode.CALENDAR, null, 60, false, 50, 90, List.of()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new SlaPolicyTerms(PRIORITY, null, null, null, 60, false, 50, 90, List.of()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> SlaPolicy.create(UUID.randomUUID(), null, T0)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void shouldAllowAWholeTargetAtCriticalHundredPercent() {
        assertThat(terms(SlaTimingMode.CALENDAR, null, null, 60, 99, 100, 999).criticalPct()).isEqualTo(100);
    }
}
