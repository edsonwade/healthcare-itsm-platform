package com.itsupport.commandcenter.ticket.application;

import java.time.Instant;

/**
 * A ticket as an exported file shows it: the 13 values of the EasyVista list. {@code status} is a
 * {@code TicketStatus} name; {@code categoryName} is {@code Category/Subcategory}, as an import reads it.
 */
public record TicketExportRow(String easyVistaReference, Instant receivedAt, String status, String requesterName,
        String subject, String categoryName, String priorityCode, TicketSourceView source) {
}
