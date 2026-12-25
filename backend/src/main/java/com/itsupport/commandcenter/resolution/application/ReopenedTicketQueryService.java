package com.itsupport.commandcenter.resolution.application;

import com.itsupport.commandcenter.resolution.application.ReopenedTicketViews.ReopenedTicketView;
import com.itsupport.commandcenter.resolution.application.port.ReopenedTicketReadPort;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** ListReopenedTickets (Doc §3.7). Every signed-in role reads. */
@Service
@Transactional(readOnly = true)
public class ReopenedTicketQueryService {

    private final ReopenedTicketReadPort tickets;

    public ReopenedTicketQueryService(ReopenedTicketReadPort tickets) {
        this.tickets = tickets;
    }

    /**
     * Every ticket reopened at least once, whatever its status is now (archived included), latest
     * reopening first. The order is fixed.
     */
    public Page<ReopenedTicketView> reopened(int page, int size) {
        Pageable request = PageRequest.of(page, size);
        return new PageImpl<>(tickets.reopened(request.getOffset(), size), request, tickets.countReopened());
    }
}
