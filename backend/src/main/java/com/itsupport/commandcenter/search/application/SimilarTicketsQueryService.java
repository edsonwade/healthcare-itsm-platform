package com.itsupport.commandcenter.search.application;

import com.itsupport.commandcenter.search.application.port.SimilarTicketsPort;
import com.itsupport.commandcenter.search.application.port.SimilarTicketsPort.Subject;
import com.itsupport.commandcenter.search.application.port.SimilarTicketsPort.WeightedWord;
import com.itsupport.commandcenter.search.domain.SimilarityScore;
import com.itsupport.commandcenter.search.domain.SimilarityTerms;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import com.itsupport.commandcenter.ticket.application.TicketView;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Similar historical tickets (Doc §3.15). Informational: it only reads, and nothing in the
 * application applies an old solution to a ticket.
 */
@Service
@Transactional(readOnly = true)
public class SimilarTicketsQueryService {

    private final TicketQueryService tickets;
    private final SimilarTicketsPort similar;

    public SimilarTicketsQueryService(TicketQueryService tickets, SimilarTicketsPort similar) {
        this.tickets = tickets;
        this.similar = similar;
    }

    /**
     * The resolved tickets most like the given one, best first; none when nothing comes close.
     *
     * @throws com.itsupport.commandcenter.shared.error.NotFoundException when the ticket does not exist
     */
    public List<SimilarTicketView> similarTo(UUID ticketId, int limit) {
        TicketView ticket = tickets.ticket(ticketId);
        List<String> words = SimilarityTerms.of(ticket.subject(), ticket.errorMessage());
        if (words.isEmpty()) {
            return List.of();
        }
        List<Long> frequencies = similar.frequencies(ticketId, words);
        List<Integer> points = SimilarityScore.wordPoints(frequencies);
        List<WeightedWord> known = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            if (frequencies.get(i) > 0) {
                known.add(new WeightedWord(words.get(i), points.get(i)));
            }
        }
        if (known.isEmpty()) {
            return List.of();
        }
        Subject subject = new Subject(ticketId, known, ticket.categoryId(), ticket.subcategoryId(), ticket.tagIds());
        List<UUID> ids = similar.mostSimilar(subject, limit);
        return ids.isEmpty() ? List.of() : similar.cases(subject, ids);
    }
}
