package com.itsupport.commandcenter.search.application.query;

import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * AdvancedSearch (APPLICATION_ARCHITECTURE.md §4): the text to look for and optional filters.
 *
 * @param text            what the user typed, see {@code SearchText}
 * @param sources         where to look; none means everywhere
 * @param ticketStatuses  ticket status names; articles have no ticket status, so with this filter none is returned
 * @param priorityCodes   P1 to P5; articles have no priority, so with this filter none is returned
 * @param categoryId      category or subcategory of the ticket, or category of the article
 * @param tagId           tag of the ticket or of the article
 * @param from            first instant included: ticket received, investigation or article created, ticket resolved
 * @param to              first instant left out
 * @param includeArchived also archived tickets (with their investigations and resolutions) and archived articles;
 *                        asking for the ticket status ARCHIVED includes those tickets without it
 */
public record AdvancedSearchQuery(String text, Set<SearchSource> sources, Set<String> ticketStatuses,
        Set<String> priorityCodes, UUID categoryId, UUID tagId, Instant from, Instant to, boolean includeArchived) {

    public AdvancedSearchQuery {
        text = text == null ? "" : text.strip();
        ticketStatuses = ticketStatuses == null ? Set.of() : Set.copyOf(ticketStatuses);
        priorityCodes = priorityCodes == null ? Set.of() : Set.copyOf(priorityCodes);
        EnumSet<SearchSource> wanted = EnumSet.noneOf(SearchSource.class);
        wanted.addAll(sources == null || sources.isEmpty() ? Arrays.asList(SearchSource.values()) : sources);
        if (!ticketStatuses.isEmpty() || !priorityCodes.isEmpty()) {
            wanted.remove(SearchSource.ARTICLE);
        }
        sources = Set.copyOf(wanted);
    }

    public static AdvancedSearchQuery text(String text) {
        return new AdvancedSearchQuery(text, null, null, null, null, null, null, null, false);
    }
}
