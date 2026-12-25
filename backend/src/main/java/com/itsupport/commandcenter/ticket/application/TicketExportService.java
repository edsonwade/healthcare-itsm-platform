package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.catalog.application.CatalogQueryService;
import com.itsupport.commandcenter.catalog.application.CategoryView;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.ticket.application.query.TicketSearchQuery;
import com.itsupport.commandcenter.ticket.domain.Ticket;
import com.itsupport.commandcenter.ticket.domain.TicketRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads every ticket of an export at once. Owner only: the rows hold personal data. */
@Service
@Transactional(readOnly = true)
@PreAuthorize("hasRole('OWNER')")
public class TicketExportService {

    private final TicketRepository tickets;
    private final CatalogQueryService catalog;
    private final CurrentActor actor;

    public TicketExportService(TicketRepository tickets, CatalogQueryService catalog, CurrentActor actor) {
        this.tickets = tickets;
        this.catalog = catalog;
        this.actor = actor;
    }

    /**
     * The matching tickets, newest first.
     *
     * @throws DomainRuleViolationException (422) when more than {@code maxRows} match: a file never
     *                                      leaves tickets out silently
     */
    public List<TicketExportRow> rows(TicketSearchQuery query, int maxRows) {
        Specification<Ticket> matching = TicketSpecifications.matching(query, actor.userId().orElse(null));
        long found = tickets.count(matching);
        if (found > maxRows) {
            throw new DomainRuleViolationException("The export has " + found + " tickets, more than the limit of "
                    + maxRows + ". Narrow the filters and export the parts.");
        }
        Map<UUID, String> categories = categoryNames();
        return tickets.findAll(matching, Sort.by(Sort.Order.desc("receivedAt"), Sort.Order.asc("id"))).stream()
                .map(ticket -> new TicketExportRow(ticket.getEasyVistaReference().value(), ticket.getReceivedAt(),
                        ticket.getStatus().name(), ticket.getRequesterName(), ticket.getSubject(),
                        categories.get(ticket.getSubcategoryId() == null
                                ? ticket.getCategoryId() : ticket.getSubcategoryId()),
                        ticket.getPriorityCode(), TicketViews.source(ticket.sourceDetails())))
                .toList();
    }

    /** Inactive categories too: a ticket keeps the one it was given. */
    private Map<UUID, String> categoryNames() {
        Map<UUID, String> names = new HashMap<>();
        for (CategoryView category : catalog.categoryTree(true)) {
            names.put(category.id(), category.name());
            category.subcategories().forEach(sub -> names.put(sub.id(), category.name() + "/" + sub.name()));
        }
        return names;
    }
}
