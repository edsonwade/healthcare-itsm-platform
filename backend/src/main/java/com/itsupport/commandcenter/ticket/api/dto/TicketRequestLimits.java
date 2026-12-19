package com.itsupport.commandcenter.ticket.api.dto;

/** Size limits of ticket request fields stored as unbounded text. */
final class TicketRequestLimits {

    static final int TEXT_MAX = 20_000;
    static final int TAGS_MAX = 20;

    private TicketRequestLimits() {
    }
}
