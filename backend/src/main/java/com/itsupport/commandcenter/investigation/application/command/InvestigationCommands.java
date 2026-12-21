package com.itsupport.commandcenter.investigation.application.command;

import java.util.UUID;

/** Commands of the investigation module. */
public final class InvestigationCommands {

    private InvestigationCommands() {
    }

    /** The Doc §3.5 text of an investigation; only the title is required. */
    public record InvestigationFields(String title, String symptoms, String notes, String findings, String rootCause,
            String actionsTaken) {
    }

    /** RecordInvestigation (APPLICATION_ARCHITECTURE.md §4): a new open investigation of a ticket. */
    public record RecordInvestigationCommand(UUID ticketId, InvestigationFields fields) {
    }

    /** Replaces the text of an open investigation; needs the version last read. */
    public record UpdateInvestigationCommand(UUID investigationId, long expectedVersion, InvestigationFields fields) {
    }

    /** Completes an open investigation; needs the version last read. */
    public record CompleteInvestigationCommand(UUID investigationId, long expectedVersion) {
    }
}
