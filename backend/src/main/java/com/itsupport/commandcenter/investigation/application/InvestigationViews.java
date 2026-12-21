package com.itsupport.commandcenter.investigation.application;

import com.itsupport.commandcenter.investigation.domain.Investigation;
import com.itsupport.commandcenter.investigation.domain.InvestigationSession;
import com.itsupport.commandcenter.investigation.domain.TicketTimeEntry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Views the investigation module exposes; enum values travel as names. */
public final class InvestigationViews {

    private InvestigationViews() {
    }

    /**
     * An investigation with its working intervals.
     *
     * @param activeSeconds  sum of the working intervals (running ones up to {@code asOf})
     * @param elapsedSeconds from the first session to completion, or to {@code asOf} while open;
     *                       0 before any work started
     * @param running        some user is working on it at {@code asOf}
     */
    public record InvestigationView(UUID id, UUID ticketId, UUID cycleId, UUID analystId, String title, String status,
            String symptoms, String notes, String findings, String rootCause, String actionsTaken, Instant startedAt,
            Instant completedAt, long activeSeconds, long elapsedSeconds, boolean running, List<SessionView> sessions,
            Instant asOf, Instant createdAt, String createdBy, Instant updatedAt, String updatedBy, long version) {
    }

    /** One working interval; {@code workedSeconds} runs up to {@code asOf} while the interval is open. */
    public record SessionView(UUID id, UUID investigationId, UUID appUserId, Instant startedAt, Instant stoppedAt,
            String endKind, boolean running, long workedSeconds) {
    }

    /** One stage interval; {@code seconds} runs up to {@code asOf} while the ticket is still in the stage. */
    public record TimeEntryView(UUID id, UUID ticketId, UUID cycleId, String status, Instant enteredAt,
            Instant exitedAt, Long durationSeconds, boolean open, long seconds) {
    }

    static InvestigationView investigation(Investigation investigation, List<InvestigationSession> sessions,
            Instant asOf) {
        List<SessionView> views = sessions.stream().map(session -> session(session, asOf)).toList();
        long active = views.stream().mapToLong(SessionView::workedSeconds).sum();
        boolean running = views.stream().anyMatch(SessionView::running);
        return new InvestigationView(investigation.getId(), investigation.getTicketId(), investigation.getCycleId(),
                investigation.getAnalystId(), investigation.getTitle(), investigation.getStatus().name(),
                investigation.getSymptoms(), investigation.getNotes(), investigation.getFindings(),
                investigation.getRootCause(), investigation.getActionsTaken(), investigation.getStartedAt(),
                investigation.getCompletedAt(), active, elapsedSeconds(investigation, asOf), running, views, asOf,
                investigation.getCreatedAt(), investigation.getCreatedBy(), investigation.getUpdatedAt(),
                investigation.getUpdatedBy(), investigation.getVersion() == null ? 0 : investigation.getVersion());
    }

    static SessionView session(InvestigationSession session, Instant asOf) {
        return new SessionView(session.getId(), session.getInvestigationId(), session.getAppUserId(),
                session.getStartedAt(), session.getStoppedAt(),
                session.getEndKind() == null ? null : session.getEndKind().name(), session.isRunning(),
                session.workedSeconds(asOf));
    }

    static TimeEntryView timeEntry(TicketTimeEntry entry, Instant asOf) {
        return new TimeEntryView(entry.getId(), entry.getTicketId(), entry.getCycleId(), entry.getStatus(),
                entry.getEnteredAt(), entry.getExitedAt(), entry.getDurationSeconds(), entry.isOpen(),
                entry.secondsUntil(asOf));
    }

    private static long elapsedSeconds(Investigation investigation, Instant asOf) {
        Instant start = investigation.getStartedAt();
        if (start == null) {
            return 0;
        }
        Instant end = investigation.getCompletedAt() != null ? investigation.getCompletedAt() : asOf;
        return end.isBefore(start) ? 0 : Duration.between(start, end).toSeconds();
    }
}
