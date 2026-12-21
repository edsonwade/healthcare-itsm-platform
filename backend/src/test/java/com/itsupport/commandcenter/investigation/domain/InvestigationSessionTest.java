package com.itsupport.commandcenter.investigation.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InvestigationSessionTest {

    private static final Instant T0 = Instant.parse("2026-12-21T09:00:00Z");

    private static InvestigationSession running() {
        return InvestigationSession.start(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), T0);
    }

    @Test
    void shouldRunUntilEndedAndCountWorkedSecondsUpToNow() {
        InvestigationSession session = running();

        assertThat(session.isRunning()).isTrue();
        assertThat(session.getEndKind()).isNull();
        assertThat(session.workedSeconds(T0.plusSeconds(90))).isEqualTo(90);
    }

    @Test
    void shouldKeepTheWorkedSecondsOfAnEndedInterval() {
        InvestigationSession session = running();

        session.end(SessionEndKind.PAUSED, T0.plusSeconds(300));

        assertThat(session.isRunning()).isFalse();
        assertThat(session.getEndKind()).isEqualTo(SessionEndKind.PAUSED);
        assertThat(session.getStoppedAt()).isEqualTo(T0.plusSeconds(300));
        assertThat(session.workedSeconds(T0.plusSeconds(10_000))).isEqualTo(300);
    }

    @Test
    void shouldRefuseToEndTwice() {
        InvestigationSession session = running();
        session.end(SessionEndKind.STOPPED, T0.plusSeconds(60));

        assertThatThrownBy(() -> session.end(SessionEndKind.PAUSED, T0.plusSeconds(120)))
                .isInstanceOf(ConflictException.class);
        assertThat(session.getEndKind()).isEqualTo(SessionEndKind.STOPPED);
    }

    @Test
    void shouldRejectAnEndBeforeTheStart() {
        InvestigationSession session = running();

        assertThatThrownBy(() -> session.end(SessionEndKind.STOPPED, T0.minusSeconds(1)))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThat(session.isRunning()).isTrue();
    }

    @Test
    void shouldNeverCountNegativeTime() {
        assertThat(running().workedSeconds(T0.minusSeconds(30))).isZero();
    }
}
