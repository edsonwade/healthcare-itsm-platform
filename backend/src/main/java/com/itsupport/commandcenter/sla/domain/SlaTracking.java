package com.itsupport.commandcenter.sla.domain;

import com.itsupport.commandcenter.shared.error.InvalidArgumentException;
import com.itsupport.commandcenter.shared.error.InvalidStateException;
import com.itsupport.commandcenter.shared.persistence.AuditedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The SLA clock of one resolution cycle (table {@code sla_tracking}, SLA_ARCHITECTURE.md §4–§5).
 *
 * <p>The cycle keeps the policy version that was active at its start ({@code policy_id}); without
 * one it is {@link SlaState#NOT_CONFIGURED} and has no deadline, but still records its durations
 * in calendar time. Every count uses the policy's clock ({@link SlaDeadlineCalculator}): business
 * seconds for a BUSINESS policy, elapsed seconds otherwise.
 *
 * <p><b>Waiting</b>: {@code paused_since} holds the start of the current WAITING interval and
 * {@code waiting_seconds} the closed intervals, always, so waiting time is recorded even when the
 * policy does not pause the clock. When it does ({@code waiting_pauses_clock}), waiting is left out
 * of the consumed time, the state is frozen while waiting, and leaving WAITING moves the deadline
 * by the waited time: {@code deadline = cycleStart + target + waiting} on the policy's clock.
 */
@Entity
@Table(name = "sla_tracking")
public class SlaTracking extends AuditedEntity {

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "cycle_id", nullable = false, updatable = false)
    private UUID cycleId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "ticket_id", nullable = false, updatable = false)
    private UUID ticketId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "policy_id", updatable = false)
    private UUID policyId;

    @Column(name = "cycle_started_at", nullable = false, updatable = false)
    private Instant cycleStartedAt;

    @Column(name = "first_response_at")
    private Instant firstResponseAt;

    @Column(name = "investigation_started_at")
    private Instant investigationStartedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "deadline_at")
    private Instant deadlineAt;

    @Column(name = "response_deadline_at", updatable = false)
    private Instant responseDeadlineAt;

    @Column(name = "consumed_seconds", nullable = false)
    private long consumedSeconds;

    @Column(name = "waiting_seconds", nullable = false)
    private long waitingSeconds;

    @Column(name = "paused_since")
    private Instant pausedSince;

    @Column(name = "breached_at")
    private Instant breachedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "sla_state", nullable = false, length = 30)
    private SlaState state;

    @Column(name = "last_evaluated_at")
    private Instant lastEvaluatedAt;

    /** For JPA only. */
    protected SlaTracking() {
    }

    private SlaTracking(UUID id, UUID cycleId, UUID ticketId, Instant cycleStartedAt) {
        super(id);
        this.cycleId = Objects.requireNonNull(cycleId, "cycleId");
        this.ticketId = Objects.requireNonNull(ticketId, "ticketId");
        this.cycleStartedAt = Objects.requireNonNull(cycleStartedAt, "cycleStartedAt");
    }

    /**
     * Starts the clock of a cycle with the policy version active at its start, or without a policy
     * ({@code policy == null}: NOT_CONFIGURED, no deadline). A new cycle after a reopen gets the full
     * target again (SLA_ARCHITECTURE.md §7).
     *
     * @param clock the policy's clock ({@link SlaDeadlineCalculator#calendarTime()} without a policy)
     */
    public static SlaTracking start(UUID id, UUID cycleId, UUID ticketId, Instant cycleStartedAt, SlaPolicy policy,
            SlaDeadlineCalculator clock) {
        Objects.requireNonNull(clock, "clock");
        SlaTracking tracking = new SlaTracking(id, cycleId, ticketId, cycleStartedAt);
        SlaPolicyTerms terms = null;
        if (policy != null) {
            terms = policy.terms();
            tracking.policyId = policy.getId();
            tracking.deadlineAt = clock.addSeconds(cycleStartedAt, terms.targetResolutionSeconds());
            if (terms.targetResponseSeconds() != null) {
                tracking.responseDeadlineAt = clock.addSeconds(cycleStartedAt, terms.targetResponseSeconds());
            }
        }
        tracking.evaluate(cycleStartedAt, terms, clock);
        return tracking;
    }

    /** First move out of NEW; later moves do not change it. */
    public void recordFirstResponse(Instant at) {
        Objects.requireNonNull(at, "at");
        if (firstResponseAt == null) {
            firstResponseAt = at;
        }
    }

    /** First move into active work; later moves do not change it. */
    public void recordInvestigationStarted(Instant at) {
        Objects.requireNonNull(at, "at");
        if (investigationStartedAt == null) {
            investigationStartedAt = at;
        }
    }

    /** The ticket entered WAITING. Ignored when already waiting. */
    public void startWaiting(Instant at) {
        Objects.requireNonNull(at, "at");
        requireOpen();
        if (pausedSince == null) {
            pausedSince = at;
        }
    }

    /**
     * The ticket left WAITING: the interval is added to {@code waiting_seconds} and, when the policy
     * pauses the clock, the deadline moves by the waited time. Ignored when not waiting.
     */
    public void endWaiting(Instant at, SlaPolicyTerms terms, SlaDeadlineCalculator clock) {
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(clock, "clock");
        if (pausedSince == null) {
            return;
        }
        waitingSeconds += Math.max(0, clock.elapsedSeconds(pausedSince, at));
        pausedSince = null;
        if (pausesClock(terms)) {
            deadlineAt = clock.addSeconds(cycleStartedAt, Math.addExact(terms.targetResolutionSeconds(), waitingSeconds));
        }
    }

    /** Closes the cycle at {@code at} (closing a waiting interval first) and fixes its final state. */
    public SlaEvaluation resolve(Instant at, SlaPolicyTerms terms, SlaDeadlineCalculator clock) {
        Objects.requireNonNull(at, "at");
        requireOpen();
        endWaiting(at, terms, clock);
        resolvedAt = at;
        return evaluate(at, terms, clock);
    }

    /**
     * Recomputes consumed time and state at {@code now} (at resolution for a resolved cycle) and
     * stores them. {@code breached_at} is set once, to the deadline that was passed.
     *
     * @param terms the terms of {@link #getPolicyId()}; {@code null} when the cycle has no policy
     */
    public SlaEvaluation evaluate(Instant now, SlaPolicyTerms terms, SlaDeadlineCalculator clock) {
        SlaEvaluation evaluation = snapshot(now, terms, clock);
        Instant end = resolvedAt != null ? resolvedAt : now;
        consumedSeconds = evaluation.consumedSeconds();
        state = evaluation.state();
        if (breachedAt == null && (state == SlaState.BREACHED || state == SlaState.RESOLVED_OUTSIDE_SLA)) {
            breachedAt = deadlineAt != null && deadlineAt.isBefore(end) ? deadlineAt : end;
        }
        lastEvaluatedAt = now;
        return evaluation;
    }

    /**
     * The SLA at {@code now} without changing anything: what {@link #evaluate} would store. Used to
     * answer reads with live values between scheduler runs.
     */
    public SlaEvaluation snapshot(Instant now, SlaPolicyTerms terms, SlaDeadlineCalculator clock) {
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(clock, "clock");
        if ((terms == null) != (policyId == null)) {
            throw new InvalidArgumentException("sla.tracking.terms-mismatch");
        }
        Instant end = resolvedAt != null ? resolvedAt : now;
        long elapsed = Math.max(0, clock.elapsedSeconds(cycleStartedAt, end));
        long waiting = waitingSeconds + (pausedSince == null ? 0 : Math.max(0, clock.elapsedSeconds(pausedSince, end)));
        long consumed = pausesClock(terms) ? Math.max(0, elapsed - waiting) : elapsed;
        boolean paused = pausedSince != null && pausesClock(terms);
        return SlaStateEvaluator.evaluate(terms, consumed, resolvedAt != null, paused, state);
    }

    public boolean isOpen() {
        return resolvedAt == null;
    }

    public boolean isWaiting() {
        return pausedSince != null;
    }

    private static boolean pausesClock(SlaPolicyTerms terms) {
        return terms != null && terms.waitingPausesClock();
    }

    private void requireOpen() {
        if (resolvedAt != null) {
            throw new InvalidStateException("sla.tracking.resolved");
        }
    }

    public UUID getCycleId() {
        return cycleId;
    }

    public UUID getTicketId() {
        return ticketId;
    }

    public UUID getPolicyId() {
        return policyId;
    }

    public Instant getCycleStartedAt() {
        return cycleStartedAt;
    }

    public Instant getFirstResponseAt() {
        return firstResponseAt;
    }

    public Instant getInvestigationStartedAt() {
        return investigationStartedAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public Instant getDeadlineAt() {
        return deadlineAt;
    }

    public Instant getResponseDeadlineAt() {
        return responseDeadlineAt;
    }

    public long getConsumedSeconds() {
        return consumedSeconds;
    }

    public long getWaitingSeconds() {
        return waitingSeconds;
    }

    public Instant getPausedSince() {
        return pausedSince;
    }

    public Instant getBreachedAt() {
        return breachedAt;
    }

    public SlaState getState() {
        return state;
    }

    public Instant getLastEvaluatedAt() {
        return lastEvaluatedAt;
    }
}
