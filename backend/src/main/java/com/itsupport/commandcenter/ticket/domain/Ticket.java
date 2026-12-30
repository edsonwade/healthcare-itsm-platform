package com.itsupport.commandcenter.ticket.domain;

import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.persistence.AuditedEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The ticket aggregate root ({@code tickets}). The status changes only through
 * {@link #changeStatus} and {@link #unarchive}, which check {@link TicketLifecycle} and append one
 * {@link TicketStatusHistory} row per transition (APPLICATION_ARCHITECTURE.md §3). Registration
 * writes the first history row, with no previous status.
 *
 * <p>Timestamps kept here: {@code firstResponseAt} on the first move out of {@code NEW},
 * {@code investigationAt} on the first entry into {@code IN_PROGRESS}, {@code resolvedAt} on each
 * entry into {@code RESOLVED} (cleared on reopening), and {@code archivedAt} with the status to
 * restore while archived. Effects owned by other modules (resolution records and cycles, SLA
 * pauses) react to the transition; they are not this aggregate's job.
 *
 * <p>Tickets are archived, never deleted.
 */
@Entity
@Table(name = "tickets")
public class Ticket extends AuditedEntity {

    public static final int SUBJECT_MAX = 255;
    public static final int REQUESTER_MAX = 150;

    private static final Pattern PRIORITY_CODE = Pattern.compile("P[1-5]");

    @Column(name = "easyvista_reference", nullable = false, length = EasyVistaReference.MAX_LENGTH)
    private String easyvistaReference;

    @Column(name = "subject", nullable = false, length = SUBJECT_MAX)
    private String subject;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "description")
    private String description;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "error_message")
    private String errorMessage;

    @Column(name = "requester_name", length = REQUESTER_MAX)
    private String requesterName;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "category_id")
    private UUID categoryId;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "subcategory_id")
    private UUID subcategoryId;

    @Column(name = "priority_code", nullable = false, length = 2)
    private String priorityCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private TicketStatus status;

    @JdbcTypeCode(SqlTypes.UUID)
    @Column(name = "analyst_id")
    private UUID analystId;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "first_response_at")
    private Instant firstResponseAt;

    @Column(name = "investigation_at")
    private Instant investigationAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "archived_at")
    private Instant archivedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_before_archive", length = 30)
    private TicketStatus statusBeforeArchive;

    @Column(name = "requester_email", length = TicketSourceDetails.EMAIL_MAX)
    private String requesterEmail;

    @Column(name = "entity_name", length = TicketSourceDetails.ENTITY_MAX)
    private String entityName;

    @Column(name = "support_technician", length = TicketSourceDetails.TECHNICIAN_MAX)
    private String supportTechnician;

    @Column(name = "delay_state", length = TicketSourceDetails.DELAY_STATE_MAX)
    private String delayState;

    @Column(name = "release_number", length = TicketSourceDetails.RELEASE_MAX)
    private String releaseNumber;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "additional_info")
    private String additionalInfo;

    @Column(name = "affected_application", length = 255)
    private String affectedApplication;

    @JdbcTypeCode(SqlTypes.LONGVARCHAR)
    @Column(name = "pasted_text")
    private String pastedText;

    @OneToMany(cascade = CascadeType.PERSIST, fetch = FetchType.LAZY)
    @JoinColumn(name = "ticket_id", nullable = false, updatable = false)
    @OrderBy("changedAt ASC, id ASC")
    private List<TicketStatusHistory> statusHistory = new ArrayList<>();

    /** For JPA only. */
    protected Ticket() {
    }

    private Ticket(UUID id, EasyVistaReference reference, String subject, String priorityCode, Instant receivedAt) {
        super(id);
        this.easyvistaReference = Objects.requireNonNull(reference, "reference").value();
        this.subject = requiredText(subject, SUBJECT_MAX, "subject");
        this.priorityCode = priority(priorityCode);
        this.receivedAt = Objects.requireNonNull(receivedAt, "receivedAt");
        this.status = TicketStatus.NEW;
    }

    /**
     * Registers a ticket in {@code NEW} with the four quick-registration fields, and writes the
     * first history row (no previous status).
     */
    public static Ticket register(UUID id, EasyVistaReference reference, String subject, String priorityCode,
            Instant receivedAt, StatusChange registration) {
        Ticket ticket = new Ticket(id, reference, subject, priorityCode, receivedAt);
        ticket.record(registration, null, TicketStatus.NEW);
        return ticket;
    }

    /**
     * Corrects the quick-registration fields (reference, subject, priority, received time).
     *
     * @throws ConflictException (409) when the ticket is archived
     */
    public void correct(EasyVistaReference reference, String subject, String priorityCode, Instant receivedAt) {
        requireEditable();
        this.easyvistaReference = Objects.requireNonNull(reference, "reference").value();
        this.subject = requiredText(subject, SUBJECT_MAX, "subject");
        this.priorityCode = priority(priorityCode);
        this.receivedAt = Objects.requireNonNull(receivedAt, "receivedAt");
    }

    /** Archived tickets are read-only until unarchived. */
    public void requireEditable() {
        if (status == TicketStatus.ARCHIVED) {
            throw new ConflictException("ticket.archived");
        }
    }

    public static final int AFFECTED_APP_MAX = 255;

    /** Replaces the free-text details; blank values are stored as null. */
    public void describe(String description, String errorMessage, String requesterName, String affectedApplication) {
        requireEditable();
        this.description = optionalText(description, Integer.MAX_VALUE, "description");
        this.errorMessage = optionalText(errorMessage, Integer.MAX_VALUE, "error message");
        this.requesterName = optionalText(requesterName, REQUESTER_MAX, "requester name");
        this.affectedApplication = optionalText(affectedApplication, AFFECTED_APP_MAX, "affected application");
    }

    /** Keeps the original pasted text; blank values are stored as null. */
    public void recordPastedText(String text) {
        requireEditable();
        this.pastedText = optionalText(text, Integer.MAX_VALUE, "pasted text");
    }

    /**
     * Sets the category and subcategory. That the subcategory belongs to the category is checked
     * by the catalog before calling this; here only the shape is checked.
     */
    public void classify(UUID categoryId, UUID subcategoryId) {
        requireEditable();
        if (subcategoryId != null && categoryId == null) {
            throw new DomainRuleViolationException("subcategory.needs-category");
        }
        this.categoryId = categoryId;
        this.subcategoryId = subcategoryId;
    }

    /**
     * Replaces what the EasyVista list says about the ticket.
     *
     * @throws ConflictException (409) when the ticket is archived
     */
    public void recordSource(TicketSourceDetails details) {
        requireEditable();
        this.requesterEmail = details.requesterEmail();
        this.entityName = details.entityName();
        this.supportTechnician = details.supportTechnician();
        this.delayState = details.delayState();
        this.releaseNumber = details.releaseNumber();
        this.additionalInfo = details.additionalInfo();
    }

    /**
     * Moves the ticket to {@code target} and appends the history row.
     *
     * @throws ConflictException (409) for a move to the same state or one the lifecycle forbids
     * @throws DomainRuleViolationException (422) when reopening without a reason, or for text
     *         that is too long
     */
    public TicketStatusHistory changeStatus(TicketStatus target, StatusChange change) {
        Objects.requireNonNull(change, "change");
        TicketStatus previous = status;
        TicketLifecycle.requireAllowed(previous, target);
        if (target == TicketStatus.REOPENED && change.reason() == null) {
            throw new DomainRuleViolationException("ticket.reopen.reason-required");
        }
        Instant at = change.at();
        if (previous == TicketStatus.NEW && firstResponseAt == null) {
            firstResponseAt = at;
        }
        switch (target) {
            case IN_PROGRESS -> {
                if (investigationAt == null) {
                    investigationAt = at;
                }
            }
            case RESOLVED -> resolvedAt = at;
            case REOPENED -> resolvedAt = null;
            case ARCHIVED -> {
                statusBeforeArchive = previous;
                archivedAt = at;
            }
            default -> { }
        }
        status = target;
        return record(change, previous, target);
    }

    /**
     * Restores the status the ticket had when it was archived, and appends the history row.
     *
     * @throws ConflictException (409) when the ticket is not archived
     */
    public TicketStatusHistory unarchive(StatusChange change) {
        Objects.requireNonNull(change, "change");
        if (status != TicketStatus.ARCHIVED) {
            throw new ConflictException("ticket.unarchive.not-archived");
        }
        TicketStatus restored = statusBeforeArchive;
        status = restored;
        statusBeforeArchive = null;
        archivedAt = null;
        return record(change, TicketStatus.ARCHIVED, restored);
    }

    private TicketStatusHistory record(StatusChange change, TicketStatus previous, TicketStatus next) {
        TicketStatusHistory row = new TicketStatusHistory(change.historyId(), getId(), previous, next,
                change.at(), change.actor(), change.reason(), change.note());
        statusHistory.add(row);
        return row;
    }

    private static String priority(String code) {
        if (code == null || !PRIORITY_CODE.matcher(code).matches()) {
            throw new DomainRuleViolationException("ticket.priority.invalid");
        }
        return code;
    }

    static String requiredText(String value, int max, String field) {
        String text = optionalText(value, max, field);
        if (text == null) {
            throw new DomainRuleViolationException("ticket.field.required", field);
        }
        return text;
    }

    /** Oracle stores '' as NULL: blank optional text is normalized to null on both vendors. */
    static String optionalText(String value, int max, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String stripped = value.strip();
        if (stripped.length() > max) {
            throw new DomainRuleViolationException("field.max-length", field, max);
        }
        return stripped;
    }

    public EasyVistaReference getEasyVistaReference() {
        return new EasyVistaReference(easyvistaReference);
    }

    public String getSubject() {
        return subject;
    }

    public String getDescription() {
        return description;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getRequesterName() {
        return requesterName;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public UUID getSubcategoryId() {
        return subcategoryId;
    }

    public String getPriorityCode() {
        return priorityCode;
    }

    public TicketStatus getStatus() {
        return status;
    }

    public UUID getAnalystId() {
        return analystId;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public Instant getFirstResponseAt() {
        return firstResponseAt;
    }

    public Instant getInvestigationAt() {
        return investigationAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public Instant getArchivedAt() {
        return archivedAt;
    }

    public TicketStatus getStatusBeforeArchive() {
        return statusBeforeArchive;
    }

    public String getAffectedApplication() {
        return affectedApplication;
    }

    public String getPastedText() {
        return pastedText;
    }

    /** What the EasyVista list says about the ticket; every value is null until an import brings it. */
    public TicketSourceDetails sourceDetails() {
        return new TicketSourceDetails(requesterEmail, entityName, supportTechnician, delayState, releaseNumber,
                additionalInfo);
    }

    /** Registration first, then one row per transition, oldest first. */
    public List<TicketStatusHistory> getStatusHistory() {
        return Collections.unmodifiableList(statusHistory);
    }
}
