package com.itsupport.commandcenter.investigation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TicketTimeEntryTest {

    private static final Instant T0 = Instant.parse("2026-12-21T09:00:00Z");

    private static TicketTimeEntry open() {
        return TicketTimeEntry.enter(UUID.randomUUID(), UUID.randomUUID(), null, "TO_DO", T0);
    }

    @Test
    void shouldStayOpenAndCountUpToNowWhileTheTicketIsInTheStage() {
        TicketTimeEntry entry = open();

        assertThat(entry.isOpen()).isTrue();
        assertThat(entry.getDurationSeconds()).isNull();
        assertThat(entry.secondsUntil(T0.plusSeconds(45))).isEqualTo(45);
        assertThat(entry.secondsUntil(T0.minusSeconds(45))).isZero();
    }

    @Test
    void shouldStoreTheDurationWhenTheTicketLeavesTheStage() {
        TicketTimeEntry entry = open();

        entry.exit(T0.plusSeconds(3_725));

        assertThat(entry.isOpen()).isFalse();
        assertThat(entry.getExitedAt()).isEqualTo(T0.plusSeconds(3_725));
        assertThat(entry.getDurationSeconds()).isEqualTo(3_725L);
        assertThat(entry.secondsUntil(T0.plusSeconds(99_999))).isEqualTo(3_725);
    }

    @Test
    void shouldAllowAZeroSecondStage() {
        TicketTimeEntry entry = open();

        entry.exit(T0);

        assertThat(entry.getDurationSeconds()).isZero();
    }

    @Test
    void shouldRejectALeaveBeforeTheEntryOrASecondLeave() {
        TicketTimeEntry entry = open();
        assertThatThrownBy(() -> entry.exit(T0.minusSeconds(1))).isInstanceOf(DomainRuleViolationException.class);

        entry.exit(T0.plusSeconds(10));
        assertThatThrownBy(() -> entry.exit(T0.plusSeconds(20))).isInstanceOf(DomainRuleViolationException.class);
        assertThat(entry.getDurationSeconds()).isEqualTo(10L);
    }
}
