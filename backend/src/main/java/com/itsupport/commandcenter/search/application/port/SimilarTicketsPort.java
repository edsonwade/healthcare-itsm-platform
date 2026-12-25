package com.itsupport.commandcenter.search.application.port;

import com.itsupport.commandcenter.search.application.SimilarTicketView;
import java.util.List;
import java.util.UUID;

/**
 * Reads old tickets like a given one. An old ticket is another ticket that is resolved, or was when it
 * was archived; a reopened one is not, as its resolution did not hold.
 */
public interface SimilarTicketsPort {

    /** How many old tickets hold each word, in the order of {@code words}. */
    List<Long> frequencies(UUID ticketId, List<String> words);

    /** The ids of the old tickets most like the subject, best first; equal ones newest first. */
    List<UUID> mostSimilar(Subject subject, int limit);

    /** The given tickets with their resolution and the reason they match, in the order of {@code ids}. */
    List<SimilarTicketView> cases(Subject subject, List<UUID> ids);

    /** The ticket asked about; {@code subcategoryId} is null without one, and so is {@code categoryId}. */
    record Subject(UUID ticketId, List<WeightedWord> words, UUID categoryId, UUID subcategoryId, List<UUID> tagIds) {
    }

    /** @param points see {@link com.itsupport.commandcenter.search.domain.SimilarityScore} */
    record WeightedWord(String word, int points) {
    }
}
