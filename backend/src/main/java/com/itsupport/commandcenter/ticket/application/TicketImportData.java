package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.ticket.domain.EasyVistaReference;
import com.itsupport.commandcenter.ticket.domain.Ticket;
import com.itsupport.commandcenter.ticket.domain.TicketSourceDetails;
import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * One ticket as an imported file describes it. The first four values are required; any other may be
 * null, which means "the file does not say" and never erases what is stored. {@code status} is a
 * {@code TicketStatus} name and {@code categoryName} the category's text in the file.
 */
public record TicketImportData(String easyVistaReference, String subject, String priorityCode, Instant receivedAt,
        String status, String requesterName, String categoryName, String requesterEmail, String entityName,
        String supportTechnician, String delayState, String releaseNumber, String additionalInfo) {

    public TicketImportData {
        easyVistaReference = text(easyVistaReference);
        subject = text(subject);
        priorityCode = text(priorityCode);
        status = text(status);
        requesterName = text(requesterName);
        categoryName = text(categoryName);
        requesterEmail = text(requesterEmail);
        entityName = text(entityName);
        supportTechnician = text(supportTechnician);
        delayState = text(delayState);
        releaseNumber = text(releaseNumber);
        additionalInfo = text(additionalInfo);
    }

    /** The statuses a file's status may stand for: every one but ARCHIVED, which is this application's own. */
    public static List<String> statuses() {
        return Stream.of(TicketStatus.values()).filter(status -> status != TicketStatus.ARCHIVED)
                .map(TicketStatus::name).toList();
    }

    /** Every reason the row cannot be stored, not only the first; empty when it can. */
    public List<String> problems() {
        List<String> problems = new ArrayList<>();
        try {
            new EasyVistaReference(easyVistaReference);
        } catch (DomainRuleViolationException invalid) {
            problems.add(invalid.getMessage());
        }
        if (subject == null) {
            problems.add("The subject is required.");
        }
        tooLong(problems, subject, Ticket.SUBJECT_MAX, "subject");
        if (priorityCode == null || !priorityCode.matches("P[1-5]")) {
            problems.add("The priority must be one of P1, P2, P3, P4, P5.");
        }
        if (receivedAt == null) {
            problems.add("The creation date is required.");
        }
        if (status != null && !statuses().contains(status)) {
            problems.add("The status must be one of " + String.join(", ", statuses()) + ".");
        }
        tooLong(problems, requesterName, Ticket.REQUESTER_MAX, "requester name");
        tooLong(problems, requesterEmail, TicketSourceDetails.EMAIL_MAX, "requester email");
        tooLong(problems, entityName, TicketSourceDetails.ENTITY_MAX, "entity");
        tooLong(problems, supportTechnician, TicketSourceDetails.TECHNICIAN_MAX, "support technician");
        tooLong(problems, delayState, TicketSourceDetails.DELAY_STATE_MAX, "delay state");
        tooLong(problems, releaseNumber, TicketSourceDetails.RELEASE_MAX, "release number");
        return problems;
    }

    private static void tooLong(List<String> problems, String value, int max, String field) {
        if (value != null && value.length() > max) {
            problems.add("The " + field + " must have at most " + max + " characters.");
        }
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
