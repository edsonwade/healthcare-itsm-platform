package com.itsupport.commandcenter.ticket.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** The ticket aggregate: registration, every transition on a real ticket, history and timestamps. */
class TicketTest {

    private static final Instant RECEIVED = Instant.parse("2026-12-01T08:00:00Z");
    private static final Instant T0 = Instant.parse("2026-12-01T09:00:00Z");

    private Instant clock = T0;

    // ---------------------------------------------------------------- registration

    @Test
    void shouldRegisterInNewWithAFirstHistoryRowWithoutPreviousStatus() {
        Ticket ticket = register();

        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.NEW);
        assertThat(ticket.getEasyVistaReference().value()).isEqualTo("I-2026-0001");
        assertThat(ticket.getSubject()).isEqualTo("VPN down");
        assertThat(ticket.getPriorityCode()).isEqualTo("P2");
        assertThat(ticket.getReceivedAt()).isEqualTo(RECEIVED);
        assertThat(ticket.getFirstResponseAt()).isNull();
        assertThat(ticket.getStatusHistory()).singleElement().satisfies(row -> {
            assertThat(row.getTicketId()).isEqualTo(ticket.getId());
            assertThat(row.getPreviousStatus()).isNull();
            assertThat(row.getNewStatus()).isEqualTo(TicketStatus.NEW);
            assertThat(row.getChangedAt()).isEqualTo(T0.plus(Duration.ofMinutes(1)));
            assertThat(row.getChangedBy()).isEqualTo("user-1");
        });
    }

    @Test
    void shouldRefuseInvalidRegistrationData() {
        EasyVistaReference reference = new EasyVistaReference("I-1");
        assertThatThrownBy(() -> Ticket.register(UUID.randomUUID(), reference, " ", "P1", RECEIVED, change(null)))
                .isInstanceOf(DomainRuleViolationException.class).hasMessage("The subject is required.");
        assertThatThrownBy(() -> Ticket.register(UUID.randomUUID(), reference, "x".repeat(256), "P1", RECEIVED,
                change(null)))
                .isInstanceOf(DomainRuleViolationException.class);
        for (String priority : new String[] {null, "P0", "P6", "p1", "P10"}) {
            assertThatThrownBy(() -> Ticket.register(UUID.randomUUID(), reference, "s", priority, RECEIVED,
                    change(null)))
                    .isInstanceOf(DomainRuleViolationException.class)
                    .hasMessage("The priority must be one of P1, P2, P3, P4, P5.");
        }
    }

    @Test
    void shouldNormalizeDetailsAndRefuseASubcategoryWithoutCategory() {
        Ticket ticket = register();
        UUID category = UUID.randomUUID();
        UUID subcategory = UUID.randomUUID();

        ticket.describe("  Users cannot connect  ", " ", null, null);
        ticket.classify(category, subcategory);

        assertThat(ticket.getDescription()).isEqualTo("Users cannot connect");
        assertThat(ticket.getErrorMessage()).isNull();
        assertThat(ticket.getCategoryId()).isEqualTo(category);
        assertThat(ticket.getSubcategoryId()).isEqualTo(subcategory);
        assertThatThrownBy(() -> ticket.classify(null, subcategory)).isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(() -> ticket.describe(null, null, "x".repeat(151), null))
                .isInstanceOf(DomainRuleViolationException.class);
    }

    // ---------------------------------------------------------------- every transition (AC-1, AC-2)

    static Stream<Arguments> everyPair() {
        List<Arguments> pairs = new ArrayList<>();
        for (TicketStatus from : TicketStatus.values()) {
            for (TicketStatus to : TicketStatus.values()) {
                pairs.add(Arguments.of(from, to, TicketLifecycleTest.SPEC.get(from).contains(to)));
            }
        }
        return pairs.stream();
    }

    @ParameterizedTest(name = "{0} -> {1}: allowed={2}")
    @MethodSource("everyPair")
    void shouldApplyAllowedTransitionsWithOneHistoryRowAndRefuseTheOthersUnchanged(TicketStatus from,
            TicketStatus to, boolean allowed) {
        Ticket ticket = ticketIn(from);
        int rowsBefore = ticket.getStatusHistory().size();
        StatusChange change = change("reason for " + to);

        if (allowed) {
            TicketStatusHistory row = ticket.changeStatus(to, change);

            assertThat(ticket.getStatus()).isEqualTo(to);
            assertThat(ticket.getStatusHistory()).hasSize(rowsBefore + 1).last().isSameAs(row);
            assertThat(row.getId()).isEqualTo(change.historyId());
            assertThat(row.getPreviousStatus()).isEqualTo(from);
            assertThat(row.getNewStatus()).isEqualTo(to);
            assertThat(row.getChangedAt()).isEqualTo(change.at());
            assertThat(row.getChangedBy()).isEqualTo("user-1");
            assertThat(row.getReason()).isEqualTo("reason for " + to);
        } else {
            assertThatThrownBy(() -> ticket.changeStatus(to, change)).isInstanceOf(ConflictException.class);

            assertThat(ticket.getStatus()).isEqualTo(from);
            assertThat(ticket.getStatusHistory()).hasSize(rowsBefore);
        }
    }

    // ---------------------------------------------------------------- side effects

    @Test
    void shouldStampFirstResponseOnlyOnTheFirstMoveOutOfNew() {
        Ticket ticket = register();
        Instant firstMove = tick();
        ticket.changeStatus(TicketStatus.TO_DO, change(null, firstMove));
        ticket.changeStatus(TicketStatus.IN_PROGRESS, change(null, tick()));

        assertThat(ticket.getFirstResponseAt()).isEqualTo(firstMove);
    }

    @Test
    void shouldStampInvestigationOnlyOnTheFirstEntryIntoInProgress() {
        Ticket ticket = register();
        Instant firstEntry = tick();
        ticket.changeStatus(TicketStatus.IN_PROGRESS, change(null, firstEntry));
        ticket.changeStatus(TicketStatus.WAITING, change(null, tick()));
        ticket.changeStatus(TicketStatus.IN_PROGRESS, change(null, tick()));

        assertThat(ticket.getInvestigationAt()).isEqualTo(firstEntry);
    }

    @Test
    void shouldStampResolutionOnEachResolveAndClearItOnReopening() {
        Ticket ticket = register();
        Instant firstResolve = tick();
        ticket.changeStatus(TicketStatus.RESOLVED, change(null, firstResolve));
        assertThat(ticket.getResolvedAt()).isEqualTo(firstResolve);

        ticket.changeStatus(TicketStatus.REOPENED, change("User says it still fails", tick()));
        assertThat(ticket.getResolvedAt()).isNull();

        ticket.changeStatus(TicketStatus.IN_PROGRESS, change(null, tick()));
        Instant secondResolve = tick();
        ticket.changeStatus(TicketStatus.RESOLVED, change(null, secondResolve));
        assertThat(ticket.getResolvedAt()).isEqualTo(secondResolve);
    }

    @Test
    void shouldRequireAReasonToReopenAndWriteNothingWithoutOne() {
        Ticket ticket = ticketIn(TicketStatus.RESOLVED);
        int rows = ticket.getStatusHistory().size();

        assertThatThrownBy(() -> ticket.changeStatus(TicketStatus.REOPENED, change("   ")))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessage("A reason is required to reopen a ticket.");
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(ticket.getStatusHistory()).hasSize(rows);
    }

    @Test
    void shouldArchiveAndUnarchiveBackToThePreviousStatusWithAHistoryRowEach() {
        for (TicketStatus before : List.of(TicketStatus.NEW, TicketStatus.TO_DO, TicketStatus.RESOLVED)) {
            Ticket ticket = ticketIn(before);
            Instant archivedAt = tick();

            ticket.changeStatus(TicketStatus.ARCHIVED, change("Duplicate", archivedAt));
            assertThat(ticket.getStatus()).isEqualTo(TicketStatus.ARCHIVED);
            assertThat(ticket.getArchivedAt()).isEqualTo(archivedAt);
            assertThat(ticket.getStatusBeforeArchive()).isEqualTo(before);

            int rows = ticket.getStatusHistory().size();
            TicketStatusHistory row = ticket.unarchive(change("Archived by mistake"));

            assertThat(ticket.getStatus()).isEqualTo(before);
            assertThat(ticket.getArchivedAt()).isNull();
            assertThat(ticket.getStatusBeforeArchive()).isNull();
            assertThat(ticket.getStatusHistory()).hasSize(rows + 1);
            assertThat(row.getPreviousStatus()).isEqualTo(TicketStatus.ARCHIVED);
            assertThat(row.getNewStatus()).isEqualTo(before);
            assertThat(row.getReason()).isEqualTo("Archived by mistake");
        }
    }

    @Test
    void shouldRefuseToUnarchiveATicketThatIsNotArchived() {
        for (TicketStatus status : TicketStatus.values()) {
            if (status == TicketStatus.ARCHIVED) {
                continue;
            }
            Ticket ticket = ticketIn(status);
            int rows = ticket.getStatusHistory().size();

            assertThatThrownBy(() -> ticket.unarchive(change(null)))
                    .isInstanceOf(ConflictException.class)
                    .hasMessage("Only an archived ticket can be unarchived.");
            assertThat(ticket.getStatus()).isEqualTo(status);
            assertThat(ticket.getStatusHistory()).hasSize(rows);
        }
    }

    @Test
    void shouldKeepTheWholeHistoryInOrder() {
        Ticket ticket = register();
        ticket.changeStatus(TicketStatus.IN_PROGRESS, change(null));
        ticket.changeStatus(TicketStatus.WAITING, change(null));
        ticket.changeStatus(TicketStatus.RESOLVED, change(null));
        ticket.changeStatus(TicketStatus.ARCHIVED, change(null));
        ticket.unarchive(change(null));

        assertThat(ticket.getStatusHistory())
                .extracting(TicketStatusHistory::getPreviousStatus, TicketStatusHistory::getNewStatus)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(null, TicketStatus.NEW),
                        org.assertj.core.groups.Tuple.tuple(TicketStatus.NEW, TicketStatus.IN_PROGRESS),
                        org.assertj.core.groups.Tuple.tuple(TicketStatus.IN_PROGRESS, TicketStatus.WAITING),
                        org.assertj.core.groups.Tuple.tuple(TicketStatus.WAITING, TicketStatus.RESOLVED),
                        org.assertj.core.groups.Tuple.tuple(TicketStatus.RESOLVED, TicketStatus.ARCHIVED),
                        org.assertj.core.groups.Tuple.tuple(TicketStatus.ARCHIVED, TicketStatus.RESOLVED));
        assertThatThrownBy(() -> ticket.getStatusHistory().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void shouldCorrectQuickFieldsButKeepArchivedTicketsReadOnly() {
        Ticket ticket = register();
        Instant received = RECEIVED.minus(Duration.ofHours(2));

        ticket.correct(new EasyVistaReference("I-2026-0002"), " New subject ", "P1", received);

        assertThat(ticket.getEasyVistaReference().value()).isEqualTo("I-2026-0002");
        assertThat(ticket.getSubject()).isEqualTo("New subject");
        assertThat(ticket.getPriorityCode()).isEqualTo("P1");
        assertThat(ticket.getReceivedAt()).isEqualTo(received);

        ticket.changeStatus(TicketStatus.ARCHIVED, change(null));
        EasyVistaReference reference = new EasyVistaReference("I-3");
        assertThatThrownBy(() -> ticket.correct(reference, "s", "P2", RECEIVED))
                .isInstanceOf(ConflictException.class)
                .hasMessage("The ticket is archived. Unarchive it before changing it.");
        assertThatThrownBy(() -> ticket.describe("d", null, null, null)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> ticket.classify(null, null)).isInstanceOf(ConflictException.class);
        assertThat(ticket.getSubject()).isEqualTo("New subject");
    }

    @Test
    void shouldValidateTheChangeData() {
        assertThatThrownBy(() -> new StatusChange(UUID.randomUUID(), T0, " ", null, null))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(() -> new StatusChange(UUID.randomUUID(), T0, "u", "x".repeat(501), null))
                .isInstanceOf(DomainRuleViolationException.class);
        assertThatThrownBy(() -> new StatusChange(UUID.randomUUID(), T0, "u", null, "x".repeat(2001)))
                .isInstanceOf(DomainRuleViolationException.class);
        StatusChange change = new StatusChange(UUID.randomUUID(), T0, " u ", " ", "  note ");
        assertThat(change.actor()).isEqualTo("u");
        assertThat(change.reason()).isNull();
        assertThat(change.note()).isEqualTo("note");
    }

    // ---------------------------------------------------------------- helpers

    private Ticket register() {
        return Ticket.register(UUID.randomUUID(), new EasyVistaReference(" I-2026-0001 "), " VPN down ", "P2",
                RECEIVED, change(null));
    }

    /** A ticket brought into {@code status} through allowed transitions only. */
    private Ticket ticketIn(TicketStatus status) {
        Ticket ticket = register();
        switch (status) {
            case NEW -> { }
            case REOPENED -> {
                ticket.changeStatus(TicketStatus.RESOLVED, change(null));
                ticket.changeStatus(TicketStatus.REOPENED, change("Still failing"));
            }
            default -> ticket.changeStatus(status, change(null));
        }
        assertThat(ticket.getStatus()).isEqualTo(status);
        return ticket;
    }

    private StatusChange change(String reason) {
        return change(reason, tick());
    }

    private StatusChange change(String reason, Instant at) {
        return new StatusChange(UUID.randomUUID(), at, "user-1", reason, null);
    }

    private Instant tick() {
        clock = clock.plus(Duration.ofMinutes(1));
        return clock;
    }
}
