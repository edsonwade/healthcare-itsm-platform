package com.itsupport.commandcenter.ticket.domain;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;

/**
 * What the EasyVista list says about a ticket and the application only keeps for reference, as the
 * imported file has it. The technician is a name, not one of the application's analysts, and the
 * delay state is EasyVista's own indicator, not the SLA computed here. Blank becomes null.
 *
 * @throws DomainRuleViolationException (422) for text that is too long
 */
public record TicketSourceDetails(String requesterEmail, String entityName, String supportTechnician,
        String delayState, String releaseNumber, String additionalInfo) {

    public static final int EMAIL_MAX = 254;
    public static final int ENTITY_MAX = 255;
    public static final int TECHNICIAN_MAX = 150;
    public static final int DELAY_STATE_MAX = 50;
    public static final int RELEASE_MAX = 100;

    public static final TicketSourceDetails EMPTY = new TicketSourceDetails(null, null, null, null, null, null);

    public TicketSourceDetails {
        requesterEmail = Ticket.optionalText(requesterEmail, EMAIL_MAX, "requester email");
        entityName = Ticket.optionalText(entityName, ENTITY_MAX, "entity");
        supportTechnician = Ticket.optionalText(supportTechnician, TECHNICIAN_MAX, "support technician");
        delayState = Ticket.optionalText(delayState, DELAY_STATE_MAX, "delay state");
        releaseNumber = Ticket.optionalText(releaseNumber, RELEASE_MAX, "release number");
        additionalInfo = Ticket.optionalText(additionalInfo, Integer.MAX_VALUE, "additional information");
    }
}
