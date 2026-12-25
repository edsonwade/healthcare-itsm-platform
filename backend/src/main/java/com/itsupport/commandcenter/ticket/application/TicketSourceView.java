package com.itsupport.commandcenter.ticket.application;

/**
 * What the imported EasyVista list says about a ticket, as the file has it; each value may be null.
 * {@code delayState} is EasyVista's own indicator, not the SLA computed by this application.
 */
public record TicketSourceView(String requesterEmail, String entityName, String supportTechnician,
        String delayState, String releaseNumber, String additionalInfo) {
}
