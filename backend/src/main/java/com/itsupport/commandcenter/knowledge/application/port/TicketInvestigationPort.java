package com.itsupport.commandcenter.knowledge.application.port;

import java.util.Optional;
import java.util.UUID;

/** What create-from-ticket needs from the investigations of a ticket. */
public interface TicketInvestigationPort {

    /** The text of the ticket's most recently recorded investigation, if it has any. */
    Optional<InvestigationNotes> latest(UUID ticketId);

    /** Every field may be {@code null}. */
    record InvestigationNotes(String symptoms, String findings, String rootCause, String actionsTaken) {
    }
}
