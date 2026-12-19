package com.itsupport.commandcenter.ticket.domain;

import static com.itsupport.commandcenter.ticket.domain.TicketStatus.ARCHIVED;
import static com.itsupport.commandcenter.ticket.domain.TicketStatus.IN_PROGRESS;
import static com.itsupport.commandcenter.ticket.domain.TicketStatus.NEW;
import static com.itsupport.commandcenter.ticket.domain.TicketStatus.REOPENED;
import static com.itsupport.commandcenter.ticket.domain.TicketStatus.RESOLVED;
import static com.itsupport.commandcenter.ticket.domain.TicketStatus.TO_DO;
import static com.itsupport.commandcenter.ticket.domain.TicketStatus.WAITING;

import com.itsupport.commandcenter.shared.error.ConflictException;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The allowed status transitions of APPLICATION_ARCHITECTURE.md §3.
 *
 * <pre>
 * NEW         → TO_DO, IN_PROGRESS, WAITING, RESOLVED, ARCHIVED
 * TO_DO       → IN_PROGRESS, WAITING, RESOLVED, ARCHIVED
 * IN_PROGRESS → TO_DO, WAITING, RESOLVED
 * WAITING     → TO_DO, IN_PROGRESS, RESOLVED
 * RESOLVED    → REOPENED, ARCHIVED
 * REOPENED    → IN_PROGRESS, WAITING, RESOLVED
 * ARCHIVED    → none (terminal; only "unarchive" leaves it, restoring the previous status)
 * </pre>
 *
 * A move to the same state, or to a state not listed, is a lifecycle conflict (409).
 */
public final class TicketLifecycle {

    private static final Map<TicketStatus, Set<TicketStatus>> ALLOWED = allowed();

    private TicketLifecycle() {
    }

    /** The states a ticket in {@code from} may move to; empty for {@code ARCHIVED}. */
    public static Set<TicketStatus> allowedTargets(TicketStatus from) {
        return ALLOWED.get(Objects.requireNonNull(from, "from"));
    }

    public static boolean isAllowed(TicketStatus from, TicketStatus to) {
        return allowedTargets(from).contains(Objects.requireNonNull(to, "to"));
    }

    /**
     * @throws ConflictException (409) when the move is to the same state or is not allowed
     */
    public static void requireAllowed(TicketStatus from, TicketStatus to) {
        if (Objects.requireNonNull(from, "from") == Objects.requireNonNull(to, "to")) {
            throw new ConflictException("The ticket is already " + from + ".");
        }
        if (from == ARCHIVED) {
            throw new ConflictException("The ticket is archived. Unarchive it before changing its status.");
        }
        if (!isAllowed(from, to)) {
            throw new ConflictException("A ticket cannot move from " + from + " to " + to + ".");
        }
    }

    private static Map<TicketStatus, Set<TicketStatus>> allowed() {
        Map<TicketStatus, Set<TicketStatus>> map = new EnumMap<>(TicketStatus.class);
        map.put(NEW, targets(EnumSet.of(TO_DO, IN_PROGRESS, WAITING, RESOLVED, ARCHIVED)));
        map.put(TO_DO, targets(EnumSet.of(IN_PROGRESS, WAITING, RESOLVED, ARCHIVED)));
        map.put(IN_PROGRESS, targets(EnumSet.of(TO_DO, WAITING, RESOLVED)));
        map.put(WAITING, targets(EnumSet.of(TO_DO, IN_PROGRESS, RESOLVED)));
        map.put(RESOLVED, targets(EnumSet.of(REOPENED, ARCHIVED)));
        map.put(REOPENED, targets(EnumSet.of(IN_PROGRESS, WAITING, RESOLVED)));
        map.put(ARCHIVED, targets(EnumSet.noneOf(TicketStatus.class)));
        return Collections.unmodifiableMap(map);
    }

    private static Set<TicketStatus> targets(EnumSet<TicketStatus> set) {
        return Collections.unmodifiableSet(set);
    }
}
