package com.itsupport.commandcenter.importexport.application;

import com.itsupport.commandcenter.importexport.application.port.ExportFileWriter;
import com.itsupport.commandcenter.importexport.domain.ExportFileType;
import com.itsupport.commandcenter.importexport.domain.ImportColumn;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.ForbiddenOperationException;
import com.itsupport.commandcenter.ticket.application.CurrentActor;
import com.itsupport.commandcenter.ticket.application.TicketExportRow;
import com.itsupport.commandcenter.ticket.application.TicketExportService;
import com.itsupport.commandcenter.ticket.application.query.TicketSearchQuery;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code ExportTickets}: the 13 columns of the EasyVista list, in a file the import reads back. Owner
 * only: the file holds personal data. Every export is announced for the audit log.
 */
@Service
@Transactional(readOnly = true)
@PreAuthorize("hasRole('OWNER')")
public class ExportTicketsService {

    private final Map<ExportFileType, ExportFileWriter> writers = new EnumMap<>(ExportFileType.class);
    private final TicketExportService tickets;
    private final ImportProperties properties;
    private final CurrentActor actor;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    ExportTicketsService(List<ExportFileWriter> writers, TicketExportService tickets, ImportProperties properties,
            CurrentActor actor, ApplicationEventPublisher events, Clock clock) {
        writers.forEach(writer -> this.writers.put(writer.type(), writer));
        this.tickets = tickets;
        this.properties = properties;
        this.actor = actor;
        this.events = events;
        this.clock = clock;
    }

    /**
     * @param format   {@link ExportFileType} name, in any case
     * @param timeZone zone the creation dates are written in
     * @throws DomainRuleViolationException (422) for an unknown time zone, or more tickets than one
     *                                      file may have (the limit of the import)
     */
    public ExportFile export(String format, String timeZone, TicketSearchQuery query) {
        UUID user = actor.userId().orElseThrow(() -> new ForbiddenOperationException("Sign in to export tickets."));
        ExportFileType type = ExportFileType.valueOf(format.toUpperCase(Locale.ROOT));
        ZoneId zone = ZoneId.of(ImportPreviewService.zone(timeZone));
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        List<ExportFileWriter.Row> rows = tickets.rows(query, properties.maxRows()).stream()
                .map(ticket -> row(ticket, zone)).toList();
        byte[] content = writers.get(type).write(rows);
        events.publishEvent(new TicketsExported(user, type.name(), rows.size(),
                !query.equals(TicketSearchQuery.all()), now));
        return new ExportFile("tickets-" + LocalDate.ofInstant(now, zone) + "."
                + type.name().toLowerCase(Locale.ROOT), type.contentType(), content);
    }

    private static ExportFileWriter.Row row(TicketExportRow ticket, ZoneId zone) {
        Map<ImportColumn, String> texts = new EnumMap<>(ImportColumn.class);
        texts.put(ImportColumn.REFERENCE, ticket.easyVistaReference());
        texts.put(ImportColumn.STATUS, ImportRowEvaluator.fileStatus(ticket.status()));
        texts.put(ImportColumn.REQUESTER, ticket.requesterName());
        texts.put(ImportColumn.SUBJECT, ticket.subject());
        texts.put(ImportColumn.CATEGORY, ticket.categoryName());
        // EasyVista writes 1 to 5.
        texts.put(ImportColumn.PRIORITY, ticket.priorityCode().replaceFirst("^P", ""));
        texts.put(ImportColumn.ENTITY, ticket.source().entityName());
        texts.put(ImportColumn.REQUESTER_EMAIL, ticket.source().requesterEmail());
        texts.put(ImportColumn.SUPPORT_TECHNICIAN, ticket.source().supportTechnician());
        texts.put(ImportColumn.DELAY_STATE, ticket.source().delayState());
        texts.put(ImportColumn.RELEASE_NUMBER, ticket.source().releaseNumber());
        texts.put(ImportColumn.ADDITIONAL_INFO, ticket.source().additionalInfo());
        return new ExportFileWriter.Row(LocalDateTime.ofInstant(ticket.receivedAt(), zone)
                .truncatedTo(ChronoUnit.SECONDS), texts);
    }
}
