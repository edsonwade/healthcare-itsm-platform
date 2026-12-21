package com.itsupport.commandcenter.investigation.application;

import com.itsupport.commandcenter.investigation.application.port.InvestigationContextPort;
import com.itsupport.commandcenter.investigation.domain.TicketTimeEntry;
import com.itsupport.commandcenter.investigation.domain.TicketTimeEntryRepository;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Time per Kanban stage ({@code ticket_time_entries}). Called inside the transaction of the ticket
 * registration or status change, so a stage interval and the status it records commit or roll back
 * together. Not callable from the web: only the ticket event listener uses it.
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class TimeEntryCommandService {

    private final TicketTimeEntryRepository entries;
    private final InvestigationContextPort context;
    private final UuidGenerator ids;

    public TimeEntryCommandService(TicketTimeEntryRepository entries, InvestigationContextPort context,
            UuidGenerator ids) {
        this.entries = entries;
        this.context = context;
        this.ids = ids;
    }

    /** A new ticket enters its first stage at {@code at}. */
    public void onRegistered(UUID ticketId, String status, Instant at) {
        enter(ticketId, status, at);
    }

    /**
     * The ticket leaves its current stage and enters {@code to} at {@code at}. A ticket registered
     * before stages were recorded has no open entry: only the new stage is opened.
     */
    public void onStatusChanged(UUID ticketId, String to, Instant at) {
        entries.findByTicketIdAndExitedAtIsNull(ticketId).ifPresent(open -> {
            open.exit(at);
            entries.flush();
        });
        enter(ticketId, to, at);
    }

    private void enter(UUID ticketId, String status, Instant at) {
        Objects.requireNonNull(ticketId, "ticketId");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(at, "at");
        UUID cycleId = context.currentCycleId(ticketId).orElse(null);
        entries.saveAndFlush(TicketTimeEntry.enter(ids.next(), ticketId, cycleId, status, at));
    }
}
