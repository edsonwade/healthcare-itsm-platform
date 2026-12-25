package com.itsupport.commandcenter.resolution.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ResolutionCycleTest {

    private static final Instant OPENED = Instant.parse("2026-12-22T08:00:00Z");

    private static ResolutionCycle cycle() {
        return ResolutionCycle.openFirst(UUID.randomUUID(), UUID.randomUUID(), OPENED);
    }

    @Test
    void shouldOpenTheFirstCycleWithoutAReopenReason() {
        ResolutionCycle cycle = cycle();

        assertThat(cycle.getCycleNumber()).isOne();
        assertThat(cycle.getReopenReason()).isNull();
        assertThat(cycle.isOpen()).isTrue();
        assertThat(cycle.calendarSecondsUntil(OPENED.plus(Duration.ofMinutes(90)))).isEqualTo(5_400);
        assertThat(cycle.calendarSecondsUntil(OPENED.minusSeconds(5))).isZero();
    }

    @Test
    void shouldCloseOnceAndKeepItsDuration() {
        ResolutionCycle cycle = cycle();
        Instant resolved = OPENED.plus(Duration.ofHours(2));

        cycle.close(resolved);

        assertThat(cycle.isOpen()).isFalse();
        assertThat(cycle.getClosedAt()).isEqualTo(resolved);
        assertThat(cycle.calendarSecondsUntil(resolved.plus(Duration.ofDays(3)))).isEqualTo(7_200);
        assertThatThrownBy(() -> cycle.close(resolved.plusSeconds(1))).isInstanceOf(ConflictException.class);
    }

    @Test
    void shouldOpenTheNextCycleWithAReasonAndKeepTheClosedOne() {
        ResolutionCycle first = cycle();
        Instant closed = OPENED.plus(Duration.ofHours(1));
        first.close(closed);

        ResolutionCycle second = first.openNext(UUID.randomUUID(), "  Still failing ", closed);
        second.close(closed.plusSeconds(60));
        ResolutionCycle third = second.openNext(UUID.randomUUID(), "x".repeat(ResolutionCycle.REOPEN_REASON_MAX),
                closed.plusSeconds(90));

        assertThat(second.getCycleNumber()).isEqualTo(2);
        assertThat(second.getTicketId()).isEqualTo(first.getTicketId());
        assertThat(second.getReopenReason()).isEqualTo("Still failing");
        assertThat(second.getOpenedAt()).isEqualTo(closed);
        assertThat(third.getCycleNumber()).isEqualTo(3);
        assertThat(third.isOpen()).isTrue();
        assertThat(first.getClosedAt()).isEqualTo(closed);
        assertThat(first.getReopenReason()).isNull();
    }

    @Test
    void shouldRefuseANextCycleWhileOpenWithoutAReasonOrBeforeTheClosing() {
        ResolutionCycle cycle = cycle();
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> cycle.openNext(id, "Again", OPENED)).isInstanceOf(ConflictException.class);

        Instant closed = OPENED.plusSeconds(60);
        cycle.close(closed);
        for (String reason : new String[] {null, " ", "x".repeat(ResolutionCycle.REOPEN_REASON_MAX + 1)}) {
            assertThatThrownBy(() -> cycle.openNext(id, reason, closed))
                    .isInstanceOf(DomainRuleViolationException.class);
        }
        assertThatThrownBy(() -> cycle.openNext(id, "Again", closed.minusSeconds(1)))
                .isInstanceOf(DomainRuleViolationException.class);
    }

    @Test
    void shouldNumberTheCycleOfAReopenedTicketWithoutARecordedFirstCycleAsTheSecond() {
        ResolutionCycle cycle = ResolutionCycle.openAfterUnrecorded(UUID.randomUUID(), UUID.randomUUID(), "Again",
                OPENED);
        assertThat(cycle.getCycleNumber()).isEqualTo(2);
        assertThat(cycle.getReopenReason()).isEqualTo("Again");
        assertThatThrownBy(() -> ResolutionCycle.openAfterUnrecorded(UUID.randomUUID(), UUID.randomUUID(), "",
                OPENED)).isInstanceOf(DomainRuleViolationException.class);
    }

    @Test
    void shouldNotCloseBeforeItOpened() {
        ResolutionCycle cycle = cycle();
        assertThatThrownBy(() -> cycle.close(OPENED.minusSeconds(1)))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThat(cycle.isOpen()).isTrue();
    }
}
