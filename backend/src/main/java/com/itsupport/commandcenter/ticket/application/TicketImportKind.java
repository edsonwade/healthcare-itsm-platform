package com.itsupport.commandcenter.ticket.application;

/** What an imported row means for the stored tickets. */
public enum TicketImportKind {
    /** No ticket has the reference. */
    NEW,
    /** The ticket is resolved here and the file says it was reopened. */
    REOPENED,
    /** At least one other value differs. */
    CHANGED,
    /** Nothing to do. */
    UNCHANGED
}
