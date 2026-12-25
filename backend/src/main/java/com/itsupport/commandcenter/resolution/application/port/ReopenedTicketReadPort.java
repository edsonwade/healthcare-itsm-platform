package com.itsupport.commandcenter.resolution.application.port;

import com.itsupport.commandcenter.resolution.application.ReopenedTicketViews.ReopenedTicketView;
import java.util.List;

/** Reads reopened tickets across the tables of the ticket, investigation, sla and resolution modules. */
public interface ReopenedTicketReadPort {

    /** Tickets reopened at least once, latest reopening first. */
    List<ReopenedTicketView> reopened(long offset, int limit);

    /** Number of tickets reopened at least once. */
    long countReopened();
}
