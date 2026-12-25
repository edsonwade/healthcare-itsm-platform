package com.itsupport.commandcenter.resolution.domain;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One resolution cycle of a ticket ({@code ticket_resolution_cycles}): cycle 1 opens when the ticket
 * is received, each reopening opens the next one. A cycle closes once, when the ticket is
 * resolved; a ticket has at most one open cycle ({@code ux_cycles_open}).
 */
@Entity
@Table(name = "ticket_resolution_cycles")
public class ResolutionCycle extends AuditedEntity {

    public static final int REOPEN_REASON_MAX = 1_000;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "ticket_id", nullable = false, updatable = false)
    private UUID ticketId;

    @Column(name = "cycle_number", nullable = false, updatable = false)
    private int cycleNumber;

    @Column(name = "opened_at", nullable = false, updatable = false)
    private Instant openedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "reopen_reason", updatable = false, length = REOPEN_REASON_MAX)
    private String reopenReason;

    /** For JPA only. */
    protected ResolutionCycle() {
    }

    private ResolutionCycle(UUID id, UUID ticketId, int cycleNumber, Instant openedAt, String reopenReason) {
        super(id);
        this.ticketId = Objects.requireNonNull(ticketId, "ticketId");
        this.cycleNumber = cycleNumber;
        this.openedAt = Objects.requireNonNull(openedAt, "openedAt");
        this.reopenReason = reopenReason;
    }

    /** Opens cycle 1 of a ticket at {@code openedAt} (when the ticket was received). */
    public static ResolutionCycle openFirst(UUID id, UUID ticketId, Instant openedAt) {
        return new ResolutionCycle(id, ticketId, 1, openedAt, null);
    }

    /**
     * Opens the cycle that follows this one when the ticket is reopened at {@code at}. This cycle
     * stays exactly as it closed.
     *
     * @throws ConflictException when this cycle is still open
     * @throws DomainRuleViolationException without a reason, for one that is too long, or when
     *         {@code at} is before this cycle closed
     */
    public ResolutionCycle openNext(UUID id, String reason, Instant at) {
        Objects.requireNonNull(at, "at");
        if (isOpen()) {
            throw new ConflictException("Resolution cycle " + cycleNumber + " is still open.");
        }
        if (at.isBefore(closedAt)) {
            throw new DomainRuleViolationException("A cycle cannot open before the previous one closed.");
        }
        return new ResolutionCycle(id, ticketId, cycleNumber + 1, at, requireReason(reason));
    }

    /**
     * Opens the cycle of a reopened ticket whose first cycle was never recorded (registered before
     * cycles existed). It is number 2, because the ticket was already resolved once.
     */
    public static ResolutionCycle openAfterUnrecorded(UUID id, UUID ticketId, String reason, Instant at) {
        return new ResolutionCycle(id, ticketId, 2, at, requireReason(reason));
    }

    private static String requireReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new DomainRuleViolationException("A reason is required to reopen a ticket.");
        }
        String text = reason.strip();
        if (text.length() > REOPEN_REASON_MAX) {
            throw new DomainRuleViolationException("The reopening reason is longer than " + REOPEN_REASON_MAX
                    + " characters.");
        }
        return text;
    }

    /**
     * Closes the cycle when the ticket is resolved at {@code at}.
     *
     * @throws ConflictException when the cycle is already closed
     * @throws DomainRuleViolationException when {@code at} is before the cycle opened
     */
    public void close(Instant at) {
        Objects.requireNonNull(at, "at");
        if (!isOpen()) {
            throw new ConflictException("Resolution cycle " + cycleNumber + " is already closed.");
        }
        if (at.isBefore(openedAt)) {
            throw new DomainRuleViolationException("A cycle cannot close before it opened.");
        }
        this.closedAt = at;
    }

    public boolean isOpen() {
        return closedAt == null;
    }

    /** Calendar seconds from opening to closing, or up to {@code now} while the cycle is open. */
    public long calendarSecondsUntil(Instant now) {
        Instant end = isOpen() ? now : closedAt;
        return end.isBefore(openedAt) ? 0 : Duration.between(openedAt, end).toSeconds();
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public int getCycleNumber() {
        return cycleNumber;
    }

    public Instant getOpenedAt() {
        return openedAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public String getReopenReason() {
        return reopenReason;
    }
}
