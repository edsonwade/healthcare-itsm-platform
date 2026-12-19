package com.itsupport.commandcenter.ticket.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.ConflictException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Every pair of states (7 x 7 = 49) against the table of APPLICATION_ARCHITECTURE.md §3, written
 * out here independently of {@link TicketLifecycle}.
 */
class TicketLifecycleTest {

    /** APPLICATION_ARCHITECTURE.md §3, "From → Allowed targets", copied from the document. */
    static final Map<TicketStatus, Set<TicketStatus>> SPEC = Map.of(
            TicketStatus.NEW, EnumSet.of(TicketStatus.TO_DO, TicketStatus.IN_PROGRESS, TicketStatus.WAITING,
                    TicketStatus.RESOLVED, TicketStatus.ARCHIVED),
            TicketStatus.TO_DO, EnumSet.of(TicketStatus.IN_PROGRESS, TicketStatus.WAITING, TicketStatus.RESOLVED,
                    TicketStatus.ARCHIVED),
            TicketStatus.IN_PROGRESS, EnumSet.of(TicketStatus.TO_DO, TicketStatus.WAITING, TicketStatus.RESOLVED),
            TicketStatus.WAITING, EnumSet.of(TicketStatus.TO_DO, TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED),
            TicketStatus.RESOLVED, EnumSet.of(TicketStatus.REOPENED, TicketStatus.ARCHIVED),
            TicketStatus.REOPENED, EnumSet.of(TicketStatus.IN_PROGRESS, TicketStatus.WAITING, TicketStatus.RESOLVED),
            TicketStatus.ARCHIVED, EnumSet.noneOf(TicketStatus.class));

    static Stream<Arguments> everyPair() {
        List<Arguments> pairs = new ArrayList<>();
        for (TicketStatus from : TicketStatus.values()) {
            for (TicketStatus to : TicketStatus.values()) {
                pairs.add(Arguments.of(from, to, SPEC.get(from).contains(to)));
            }
        }
        return pairs.stream();
    }

    @ParameterizedTest(name = "{0} -> {1}: allowed={2}")
    @MethodSource("everyPair")
    void shouldAllowExactlyTheTransitionsOfTheLifecycleTable(TicketStatus from, TicketStatus to, boolean allowed) {
        assertThat(TicketLifecycle.isAllowed(from, to)).isEqualTo(allowed);
        if (allowed) {
            assertThatCode(() -> TicketLifecycle.requireAllowed(from, to)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> TicketLifecycle.requireAllowed(from, to)).isInstanceOf(ConflictException.class);
        }
    }

    @Test
    void shouldCoverEveryStateAndNeverAllowTheSameState() {
        assertThat(SPEC).containsOnlyKeys(TicketStatus.values());
        for (TicketStatus status : TicketStatus.values()) {
            assertThat(TicketLifecycle.allowedTargets(status)).isEqualTo(SPEC.get(status)).doesNotContain(status);
        }
    }

    @Test
    void shouldExplainWhyAMoveIsRefused() {
        assertThatThrownBy(() -> TicketLifecycle.requireAllowed(TicketStatus.WAITING, TicketStatus.WAITING))
                .hasMessage("The ticket is already WAITING.");
        assertThatThrownBy(() -> TicketLifecycle.requireAllowed(TicketStatus.ARCHIVED, TicketStatus.TO_DO))
                .hasMessage("The ticket is archived. Unarchive it before changing its status.");
        assertThatThrownBy(() -> TicketLifecycle.requireAllowed(TicketStatus.IN_PROGRESS, TicketStatus.ARCHIVED))
                .hasMessage("A ticket cannot move from IN_PROGRESS to ARCHIVED.");
    }

    @Test
    void shouldNotLetCallersChangeTheTable() {
        assertThatThrownBy(() -> TicketLifecycle.allowedTargets(TicketStatus.NEW).add(TicketStatus.REOPENED))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
