package com.itsupport.commandcenter.analytics.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfig;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfigRepository;
import com.itsupport.commandcenter.analytics.domain.PerformanceSnapshot;
import com.itsupport.commandcenter.analytics.domain.PerformanceSnapshotRepository;
import com.itsupport.commandcenter.analytics.domain.SnapshotFigures;
import com.itsupport.commandcenter.analytics.domain.SnapshotPeriodType;
import com.itsupport.commandcenter.sla.application.SlaEvaluationJob;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;

class PerformanceSnapshotJobTest {

    private static final UUID ANALYST = UUID.randomUUID();
    /** Sunday, already Monday 1 March in Auckland. */
    private static final Instant NOW = Instant.parse("2027-02-28T12:00:00Z");
    private static final int PERIODS = 2 * PerformanceSnapshotJob.LOOK_BACK;

    private final PerformanceSnapshotWriter writer = mock(PerformanceSnapshotWriter.class);
    private final PerformanceSnapshotRepository snapshots = mock(PerformanceSnapshotRepository.class);
    private final PerformanceScoreConfigRepository configs = mock(PerformanceScoreConfigRepository.class);
    private final PerformanceReadPort reads = mock(PerformanceReadPort.class);
    private final SlaEvaluationJob sla = mock(SlaEvaluationJob.class);

    @BeforeEach
    void setUp() {
        when(configs.findByActiveTrue()).thenReturn(Optional.of(mock(PerformanceScoreConfig.class)));
        when(reads.analystIds()).thenReturn(List.of(ANALYST));
    }

    @Test
    void shouldDoNothingWithoutPublishedWeights() {
        when(configs.findByActiveTrue()).thenReturn(Optional.empty());

        assertThat(run("UTC")).isEqualTo(new PerformanceSnapshotJob.Result(0, 0));
        verifyNoInteractions(writer, sla);
    }

    @Test
    void shouldOnlyLookAtClosedPeriodsOfTheConfiguredZone() {
        run("UTC");

        verify(writer).write(SnapshotPeriodType.MONTH, LocalDate.parse("2027-01-01"), null);
        verify(writer).write(SnapshotPeriodType.MONTH, LocalDate.parse("2026-02-01"), ANALYST);
        verify(writer, never()).write(eq(SnapshotPeriodType.MONTH), eq(LocalDate.parse("2027-02-01")), any());
        verify(writer, never()).write(eq(SnapshotPeriodType.WEEK), eq(LocalDate.parse("2027-02-22")), any());
        verify(writer, times(2 * PERIODS)).write(any(), any(), any());

        run("Pacific/Auckland");
        verify(writer).write(SnapshotPeriodType.MONTH, LocalDate.parse("2027-02-01"), null);
        verify(writer).write(SnapshotPeriodType.WEEK, LocalDate.parse("2027-02-22"), ANALYST);
    }

    @Test
    void shouldLeaveStoredPeriodsAlone() {
        LocalDate january = LocalDate.parse("2027-01-01");
        PerformanceSnapshot stored = PerformanceSnapshot.create(UUID.randomUUID(), null, UUID.randomUUID(),
                SnapshotPeriodType.MONTH, january, new SnapshotFigures(1, 0, 0, null, null, null, null, null),
                BigDecimal.TEN, Map.of(), NOW);
        when(snapshots.find(eq(SnapshotPeriodType.MONTH), eq(null), any(), any())).thenReturn(List.of(stored));

        run("UTC");

        verify(writer, never()).write(SnapshotPeriodType.MONTH, january, null);
        verify(writer).write(SnapshotPeriodType.MONTH, january, ANALYST);
    }

    @Test
    void shouldGoOnAfterAFailureAndCountOnlyWhatWasStored() {
        when(writer.write(any(), any(), eq(null))).thenReturn(true);
        when(writer.write(SnapshotPeriodType.WEEK, LocalDate.parse("2027-02-15"), null))
                .thenThrow(new IllegalStateException("broken"));
        when(writer.write(SnapshotPeriodType.MONTH, LocalDate.parse("2027-01-01"), null))
                .thenThrow(new DataIntegrityViolationException("already there"));

        assertThat(run("UTC")).isEqualTo(new PerformanceSnapshotJob.Result(PERIODS - 2, 2));
    }

    @Test
    void shouldBringTheSlaUpToDateBeforeStoringAnything() {
        run("UTC");

        InOrder order = inOrder(sla, writer);
        order.verify(sla).runOnce();
        order.verify(writer, times(2 * PERIODS)).write(any(), any(), any());
    }

    private PerformanceSnapshotJob.Result run(String zone) {
        SnapshotCalendar calendar = new SnapshotCalendar(ZoneId.of(zone), Clock.fixed(NOW, ZoneOffset.UTC));
        return new PerformanceSnapshotJob(writer, snapshots, configs, reads, calendar, sla).runOnce();
    }
}
