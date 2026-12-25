package com.itsupport.commandcenter.importexport.application;

import com.itsupport.commandcenter.importexport.domain.ImportColumn;
import com.itsupport.commandcenter.importexport.domain.ImportDates;
import com.itsupport.commandcenter.ticket.application.TicketImportData;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Turns the text of a row into ticket values and collects everything that is wrong with it. */
@Component
class ImportRowEvaluator {

    /** The EasyVista statuses the owner confirmed (2026-12-25). Any other is asked, never guessed. */
    private static final Map<String, String> KNOWN_STATUSES = Map.of(
            ImportColumn.fold("Assignado"), "NEW",
            ImportColumn.fold("Em Progresso"), "IN_PROGRESS",
            ImportColumn.fold("Reaberto"), "REOPENED");

    /** Older dates are a misread cell, not a ticket. */
    private static final Instant EARLIEST = Instant.parse("1990-01-01T00:00:00Z");

    private final Clock clock;

    ImportRowEvaluator(Clock clock) {
        this.clock = clock;
    }

    record Evaluated(TicketImportData data, List<String> problems) {
    }

    /** The ticket status a file's status stands for, when that is known without asking. */
    static Optional<String> knownStatus(String fileStatus) {
        return fileStatus == null ? Optional.empty()
                : Optional.ofNullable(KNOWN_STATUSES.get(ImportColumn.fold(fileStatus)));
    }

    /** How a file names a ticket status: EasyVista's word when it is known, otherwise the status itself. */
    static String fileStatus(String status) {
        return switch (status) {
            case "NEW" -> "Assignado";
            case "IN_PROGRESS" -> "Em Progresso";
            case "REOPENED" -> "Reaberto";
            default -> status;
        };
    }

    Evaluated evaluate(ImportRowValues row) {
        List<String> problems = new ArrayList<>();
        String date = row.cell(ImportColumn.RECEIVED_AT);
        Instant receivedAt = date == null ? null
                : ImportDates.parse(date, ZoneId.of(row.timeZone())).orElse(null);
        TicketImportData data = new TicketImportData(row.cell(ImportColumn.REFERENCE), row.cell(ImportColumn.SUBJECT),
                priority(row.cell(ImportColumn.PRIORITY)), receivedAt, row.status(),
                row.cell(ImportColumn.REQUESTER), row.cell(ImportColumn.CATEGORY),
                row.cell(ImportColumn.REQUESTER_EMAIL), row.cell(ImportColumn.ENTITY),
                row.cell(ImportColumn.SUPPORT_TECHNICIAN), row.cell(ImportColumn.DELAY_STATE),
                row.cell(ImportColumn.RELEASE_NUMBER), row.cell(ImportColumn.ADDITIONAL_INFO));
        problems.addAll(data.problems());
        if (date != null && receivedAt == null) {
            problems.remove("The creation date is required.");
            problems.add("The creation date '" + shortened(date) + "' is not a date (day/month/year or ISO).");
        } else if (receivedAt != null && receivedAt.isAfter(clock.instant())) {
            problems.add("The creation date is in the future: check the time zone.");
        } else if (receivedAt != null && receivedAt.isBefore(EARLIEST)) {
            problems.add("The creation date is before 1990.");
        }
        if (row.unknownStatus() != null) {
            problems.add("The status '" + shortened(row.unknownStatus()) + "' is not known: say what it stands for.");
        }
        return new Evaluated(data, problems);
    }

    /** EasyVista writes 1 to 5; {@code P1} to {@code P5} are accepted too. */
    private static String priority(String text) {
        if (text == null) {
            return null;
        }
        String code = text.strip().toUpperCase(java.util.Locale.ROOT);
        return code.matches("[1-5]") ? "P" + code : code;
    }

    private static String shortened(String text) {
        return text.length() <= 60 ? text : text.substring(0, 60) + "…";
    }
}
