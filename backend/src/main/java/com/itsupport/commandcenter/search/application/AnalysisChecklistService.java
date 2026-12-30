package com.itsupport.commandcenter.search.application;

import com.itsupport.commandcenter.search.application.AnalysisChecklistView.CheckItem;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import com.itsupport.commandcenter.ticket.application.TicketView;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds a problem summary and analysis checklist from fixed local rules (TASK-055). The checklist
 * draws on the ticket's own fields and on similar resolved tickets and their knowledge articles.
 * Informational only: it only reads and never calls an outside service (AC-3, AC-4).
 */
@Service
@Transactional(readOnly = true)
public class AnalysisChecklistService {

    private static final int SIMILAR_LIMIT = 5;
    private static final int SUMMARY_MAX = 300;

    private final TicketQueryService tickets;
    private final SimilarTicketsQueryService similar;

    public AnalysisChecklistService(TicketQueryService tickets, SimilarTicketsQueryService similar) {
        this.tickets = tickets;
        this.similar = similar;
    }

    /**
     * Problem summary and checklist for the given ticket.
     *
     * @throws com.itsupport.commandcenter.shared.error.NotFoundException when the ticket does not exist
     */
    public AnalysisChecklistView checklist(java.util.UUID ticketId) {
        TicketView ticket = tickets.ticket(ticketId);
        String summary = buildSummary(ticket);
        List<CheckItem> items = new ArrayList<>();

        addSelfChecks(items, ticket);

        List<SimilarTicketView> cases = similar.similarTo(ticketId, SIMILAR_LIMIT);
        if (cases.isEmpty()) {
            items.add(new CheckItem(
                    "No similar resolved tickets found — this may be a new type of issue.",
                    "SELF", null, ticket.easyVistaReference()));
        } else {
            addSimilarChecks(items, cases);
        }

        return new AnalysisChecklistView(summary, List.copyOf(items));
    }

    private static String buildSummary(TicketView ticket) {
        StringBuilder sb = new StringBuilder();
        sb.append(ticket.subject());
        if (ticket.affectedApplication() != null) {
            sb.append(" (").append(ticket.affectedApplication()).append(")");
        }
        if (ticket.errorMessage() != null) {
            sb.append(". Error: ").append(ticket.errorMessage());
        }
        if (ticket.description() != null && sb.length() < SUMMARY_MAX) {
            sb.append(". ").append(ticket.description());
        }
        if (sb.length() > SUMMARY_MAX) {
            return sb.substring(0, SUMMARY_MAX - 1) + "…";
        }
        return sb.toString();
    }

    private static void addSelfChecks(List<CheckItem> items, TicketView ticket) {
        if (ticket.errorMessage() != null) {
            items.add(new CheckItem(
                    "Investigate the reported error: " + truncate(ticket.errorMessage(), 200),
                    "SELF", null, ticket.easyVistaReference()));
        }
        if (ticket.affectedApplication() != null) {
            items.add(new CheckItem(
                    "Check " + ticket.affectedApplication() + " system status and recent changes.",
                    "SELF", null, ticket.easyVistaReference()));
        }
        if (ticket.description() != null) {
            items.add(new CheckItem(
                    "Review the problem description for reproduction steps.",
                    "SELF", null, ticket.easyVistaReference()));
        }
    }

    private static void addSimilarChecks(List<CheckItem> items, List<SimilarTicketView> cases) {
        for (SimilarTicketView past : cases) {
            String ref = past.ticket().easyVistaReference();
            String ticketId = past.ticket().id().toString();
            SimilarTicketView.PastResolution resolution = past.resolution();

            if (resolution.rootCause() != null) {
                items.add(new CheckItem(
                        "In " + ref + ", the root cause was: " + truncate(resolution.rootCause(), 200),
                        "TICKET", ticketId, ref));
            }
            if (resolution.summary() != null) {
                items.add(new CheckItem(
                        "Previous resolution (" + ref + "): " + truncate(resolution.summary(), 200),
                        "TICKET", ticketId, ref));
            }
            for (SimilarTicketView.Article article : past.articles()) {
                items.add(new CheckItem(
                        "See knowledge article: " + article.title(),
                        "ARTICLE", article.id().toString(), article.title()));
            }
        }
    }

    private static String truncate(String text, int max) {
        if (text.length() <= max) {
            return text;
        }
        return text.substring(0, max - 1) + "…";
    }
}
