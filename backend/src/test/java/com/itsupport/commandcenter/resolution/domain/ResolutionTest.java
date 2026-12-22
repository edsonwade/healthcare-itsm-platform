package com.itsupport.commandcenter.resolution.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import org.hibernate.annotations.Immutable;
import org.junit.jupiter.api.Test;

/** TASK-033: a resolution is never changed; a correction is a new row that supersedes it. */
class ResolutionTest {

    private static final Instant RESOLVED_AT = Instant.parse("2026-12-22T10:00:00Z");
    private static final UUID CYCLE = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final UUID TICKET = UUID.fromString("00000000-0000-7000-8000-000000000002");
    private static final UUID ANALYST = UUID.fromString("00000000-0000-7000-8000-000000000003");

    private static Resolution original() {
        return Resolution.record(UUID.randomUUID(), CYCLE, TICKET, ANALYST, RESOLVED_AT, "analyst-1",
                new ResolutionText("  Restarted the VPN client  ", "Stale tunnel", " "),
                new ResolutionMeasure(3_600, 1_800L, SlaOutcome.RESOLVED_WITHIN_SLA));
    }

    @Test
    void shouldRecordTheTextAndTheMeasureOfTheCycle() {
        Resolution resolution = original();

        assertThat(resolution.getSummary()).isEqualTo("Restarted the VPN client");
        assertThat(resolution.getRootCause()).isEqualTo("Stale tunnel");
        assertThat(resolution.getSolution()).isNull();
        assertThat(resolution.getCalendarSeconds()).isEqualTo(3_600);
        assertThat(resolution.getBusinessSeconds()).isEqualTo(1_800L);
        assertThat(resolution.getSlaOutcome()).isEqualTo(SlaOutcome.RESOLVED_WITHIN_SLA);
        assertThat(resolution.getSupersedesId()).isNull();
        assertThat(resolution.isCorrection()).isFalse();
    }

    @Test
    void shouldCreateASupersedingRowAndLeaveTheCorrectedOneAsItWas() {
        Resolution original = original();
        UUID correctionId = UUID.randomUUID();

        Resolution correction = original.correctedBy(correctionId,
                new ResolutionText("Reinstalled the VPN client", "Corrupted profile", "Reinstall"));

        assertThat(correction.getId()).isEqualTo(correctionId).isNotEqualTo(original.getId());
        assertThat(correction.getSupersedesId()).isEqualTo(original.getId());
        assertThat(correction.isCorrection()).isTrue();
        assertThat(correction.getSummary()).isEqualTo("Reinstalled the VPN client");
        assertThat(correction.getSolution()).isEqualTo("Reinstall");
        // The cycle and what was measured belong to the resolution, not to its text.
        assertThat(correction.getCycleId()).isEqualTo(CYCLE);
        assertThat(correction.getTicketId()).isEqualTo(TICKET);
        assertThat(correction.getAnalystId()).isEqualTo(ANALYST);
        assertThat(correction.getResolvedAt()).isEqualTo(RESOLVED_AT);
        assertThat(correction.getResolvedBy()).isEqualTo("analyst-1");
        assertThat(correction.getCalendarSeconds()).isEqualTo(3_600);
        assertThat(correction.getBusinessSeconds()).isEqualTo(1_800L);
        assertThat(correction.getSlaOutcome()).isEqualTo(SlaOutcome.RESOLVED_WITHIN_SLA);

        assertThat(original.getSummary()).isEqualTo("Restarted the VPN client");
        assertThat(original.getSupersedesId()).isNull();
    }

    @Test
    void shouldRequireASummaryWithinTheLimits() {
        Resolution original = original();
        assertThatThrownBy(() -> original.correctedBy(UUID.randomUUID(), new ResolutionText(" ", null, null)))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(() -> original.correctedBy(UUID.randomUUID(),
                new ResolutionText("x".repeat(Resolution.SUMMARY_MAX + 1), null, null)))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(() -> original.correctedBy(UUID.randomUUID(),
                new ResolutionText("ok", "x".repeat(Resolution.TEXT_MAX + 1), null)))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(() -> new ResolutionMeasure(-1, null, SlaOutcome.NOT_CONFIGURED))
                .isInstanceOf(DomainRuleViolationException.class);
    }

    @Test
    void shouldOfferNoWayToChangeAStoredResolution() {
        assertThat(Resolution.class.isAnnotationPresent(Immutable.class)).isTrue();
        // Public methods only read, or build a new row.
        assertThat(Arrays.stream(Resolution.class.getDeclaredMethods())
                .filter(method -> Modifier.isPublic(method.getModifiers()))
                .map(Method::getName))
                .allMatch(name -> name.startsWith("get") || name.startsWith("is") || name.equals("record")
                        || name.equals("correctedBy"));
    }

    @Test
    void shouldOfferNoUpdateOrDeletePathInTheRepository() {
        assertThat(Arrays.stream(ResolutionRepository.class.getMethods()).map(Method::getName))
                .noneMatch(name -> name.startsWith("delete") || name.startsWith("remove")
                        || name.startsWith("update") || name.equals("save") || name.equals("saveAll"))
                .contains("saveAndFlush", "findById");
    }
}
