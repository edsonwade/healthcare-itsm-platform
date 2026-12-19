package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.ticket.application.query.TicketSearchQuery;
import com.itsupport.commandcenter.ticket.domain.Favorite;
import com.itsupport.commandcenter.ticket.domain.Ticket;
import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/** The ticket list filters as a JPA criteria specification (bound parameters only, no SQL text). */
final class TicketSpecifications {

    private TicketSpecifications() {
    }

    static Specification<Ticket> matching(TicketSearchQuery query, UUID favoritesOf) {
        return (root, criteria, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!query.statuses().isEmpty()) {
                predicates.add(root.get("status").in(query.statuses().stream().map(TicketStatus::valueOf).toList()));
            } else if (!query.includeArchived()) {
                predicates.add(builder.notEqual(root.get("status"), TicketStatus.ARCHIVED));
            }
            if (!query.priorityCodes().isEmpty()) {
                predicates.add(root.get("priorityCode").in(query.priorityCodes()));
            }
            if (query.categoryId() != null) {
                predicates.add(builder.equal(root.get("categoryId"), query.categoryId()));
            }
            if (query.text() != null) {
                String pattern = "%" + escape(query.text().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(builder.or(
                        builder.like(builder.lower(root.get("easyvistaReference")), pattern, '\\'),
                        builder.like(builder.lower(root.get("subject")), pattern, '\\')));
            }
            if (query.favoritesOnly() && favoritesOf == null) {
                predicates.add(builder.disjunction());
            } else if (query.favoritesOnly()) {
                Subquery<UUID> favorite = criteria.subquery(UUID.class);
                Root<Favorite> favorites = favorite.from(Favorite.class);
                favorite.select(favorites.get("ticketId")).where(
                        builder.equal(favorites.get("appUserId"), favoritesOf));
                predicates.add(root.get("id").in(favorite));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }

    /** LIKE wildcards in the user's text are matched literally. */
    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
