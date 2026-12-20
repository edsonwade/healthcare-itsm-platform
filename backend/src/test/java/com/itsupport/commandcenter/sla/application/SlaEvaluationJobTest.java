package com.itsupport.commandcenter.sla.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.itsupport.commandcenter.sla.infrastructure.SlaEvaluationScheduler;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TASK-027: one scheduler pass counts changes and isolates a failing cycle. */
class SlaEvaluationJobTest {

    private final SlaQueryService queries = mock(SlaQueryService.class);
    private final SlaTrackingCommandService commands = mock(SlaTrackingCommandService.class);
    private final SlaEvaluationJob job = new SlaEvaluationJob(queries, commands);

    private static SlaStateChange change(String before, String after) {
        SlaTrackingView view = new SlaTrackingView(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), after, "CALENDAR", Instant.EPOCH, null, null, null, null, null, 0, 10L, 0, false, 0,
                null, Instant.EPOCH);
        return new SlaStateChange(before, view);
    }

    @Test
    void shouldEvaluateEveryOpenCycleAndCountOnlyChanges() {
        UUID same = UUID.randomUUID();
        UUID changed = UUID.randomUUID();
        UUID broken = UUID.randomUUID();
        when(queries.openTrackingIds()).thenReturn(List.of(same, broken, changed));
        when(commands.evaluate(same)).thenReturn(change("WITHIN_SLA", "WITHIN_SLA"));
        when(commands.evaluate(changed)).thenReturn(change("WITHIN_SLA", "APPROACHING"));
        when(commands.evaluate(broken)).thenThrow(new IllegalStateException("broken row"));

        SlaEvaluationJob.Result result = job.runOnce();

        assertThat(result).isEqualTo(new SlaEvaluationJob.Result(2, 1, 1));
        verify(commands).evaluate(changed);
    }

    @Test
    void shouldDoNothingWithoutOpenCycles() {
        when(queries.openTrackingIds()).thenReturn(List.of());

        assertThat(job.runOnce()).isEqualTo(new SlaEvaluationJob.Result(0, 0, 0));
    }

    @Test
    void shouldRunTheJobFromTheScheduler() {
        SlaEvaluationJob scheduled = mock(SlaEvaluationJob.class);

        new SlaEvaluationScheduler(scheduled).evaluateOpenCycles();

        verify(scheduled).runOnce();
    }

    @Test
    void shouldRefuseAStateChangeEventWithoutAChange() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> new SlaStateChanged(id, id, id, "CRITICAL", "CRITICAL", Instant.EPOCH))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new SlaStateChanged(id, id, id, "CRITICAL", "BREACHED", Instant.EPOCH).to()).isEqualTo("BREACHED");
        assertThat(change("A", "A").changed()).isFalse();
        assertThat(SlaCalendarView.time(30_600)).isEqualTo("08:30");
        assertThat(SlaCalendarView.time(30_605)).isEqualTo("08:30:05");
        assertThat(SlaCalendarView.time(86_400)).isEqualTo("24:00");
    }
}
