package com.itsupport.commandcenter.importexport.application;

import com.itsupport.commandcenter.importexport.application.ImportRowEvaluator.Evaluated;
import com.itsupport.commandcenter.importexport.application.port.ImportFileReader;
import com.itsupport.commandcenter.importexport.domain.ImportChangeKind;
import com.itsupport.commandcenter.importexport.domain.ImportColumn;
import com.itsupport.commandcenter.importexport.domain.ImportFileType;
import com.itsupport.commandcenter.importexport.domain.ImportJob;
import com.itsupport.commandcenter.importexport.domain.ImportJobRepository;
import com.itsupport.commandcenter.importexport.domain.ImportJobRow;
import com.itsupport.commandcenter.importexport.domain.ImportJobRowRepository;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.ForbiddenOperationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.ticket.application.CurrentActor;
import com.itsupport.commandcenter.ticket.application.TicketImportData;
import com.itsupport.commandcenter.ticket.application.TicketImportPlan;
import com.itsupport.commandcenter.ticket.application.TicketImportService;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code PreviewImport}: reads the file, checks every row and compares it with the stored tickets. It
 * stores the rows for the confirmation and changes no ticket. Owner only.
 */
@Service
@Transactional
@PreAuthorize("hasRole('OWNER')")
public class ImportPreviewService {

    private final Map<ImportFileType, ImportFileReader> readers = new EnumMap<>(ImportFileType.class);
    private final ImportJobRepository jobs;
    private final ImportJobRowRepository rows;
    private final ImportRowEvaluator evaluator;
    private final ImportRowCodec codec;
    private final TicketImportService tickets;
    private final CurrentActor actor;
    private final UuidGenerator ids;
    private final ImportProperties properties;

    ImportPreviewService(List<ImportFileReader> readers, ImportJobRepository jobs, ImportJobRowRepository rows,
            ImportRowEvaluator evaluator, ImportRowCodec codec, TicketImportService tickets, CurrentActor actor,
            UuidGenerator ids, ImportProperties properties) {
        readers.forEach(reader -> this.readers.put(reader.type(), reader));
        this.jobs = jobs;
        this.rows = rows;
        this.evaluator = evaluator;
        this.codec = codec;
        this.tickets = tickets;
        this.actor = actor;
        this.ids = ids;
        this.properties = properties;
    }

    /**
     * @param timeZone zone of the file's dates that have no offset
     * @return the new import's id
     * @throws DomainRuleViolationException (422) when the file as a whole cannot be used; a bad row is
     *                                      not an exception, it is reported with the row
     */
    public UUID preview(String originalName, byte[] content, String timeZone) {
        UUID user = actor.userId().orElseThrow(() -> new ForbiddenOperationException("Sign in to import files."));
        String fileName = fileName(originalName);
        ImportFileType type = ImportFileType.ofFileName(fileName).orElseThrow(() ->
                new DomainRuleViolationException("Only CSV, Excel (.xlsx) and JSON files can be imported."));
        if (content.length == 0) {
            throw new DomainRuleViolationException("The file is empty.");
        }
        if (content.length > properties.maxFileSize().toBytes()) {
            throw new DomainRuleViolationException("The file is larger than the limit.");
        }
        String zone = zone(timeZone);
        ImportTable table = ImportTable.of(readers.get(type)
                .read(content, properties.maxRows() + ImportFileReader.TITLE_SEARCH_ROWS), properties.maxRows());

        ImportJob job = jobs.save(new ImportJob(ids.next(), user, fileName, type, content.length, sha256(content)));
        Map<ImportJobRow, ImportRowValues> read = new LinkedHashMap<>();
        for (ImportTable.Record item : table.records()) {
            ImportRowValues values = new ImportRowValues(item.cells(), zone,
                    ImportRowEvaluator.knownStatus(item.cells().get(ImportColumn.STATUS)).orElse(null), List.of());
            read.put(new ImportJobRow(ids.next(), job.getId(), item.line(), codec.write(values)), values);
        }
        check(job, read);
        rows.saveAll(read.keySet());
        return job.getId();
    }

    /**
     * Records what unknown statuses of the file stand for and checks the rows again.
     *
     * @param meanings ticket status per file status
     * @throws DomainRuleViolationException (422) for a status that does not exist
     */
    public void mapStatuses(UUID id, Map<String, String> meanings) {
        ImportJob job = jobs.findById(id).orElseThrow(() -> NotFoundException.of("Import", id));
        job.requirePreviewed();
        Map<String, String> folded = new HashMap<>();
        meanings.forEach((fileStatus, status) -> {
            if (!TicketImportData.statuses().contains(status)) {
                throw new DomainRuleViolationException("The status must be one of "
                        + String.join(", ", TicketImportData.statuses()) + ".");
            }
            folded.put(ImportColumn.fold(fileStatus), status);
        });
        Map<ImportJobRow, ImportRowValues> read = new LinkedHashMap<>();
        for (ImportJobRow row : rows.findAllByImportJobIdOrderByLineNumberAsc(id)) {
            ImportRowValues values = codec.read(row);
            String fileStatus = values.cell(ImportColumn.STATUS);
            String meaning = fileStatus == null ? null : folded.get(ImportColumn.fold(fileStatus));
            read.put(row, meaning == null ? values : values.withStatus(meaning));
        }
        check(job, read);
    }

    private void check(ImportJob job, Map<ImportJobRow, ImportRowValues> read) {
        Map<String, Integer> firstLine = new HashMap<>();
        Map<ImportJobRow, TicketImportData> valid = new LinkedHashMap<>();
        read.forEach((row, values) -> {
            Evaluated evaluated = evaluator.evaluate(values);
            String reference = evaluated.data().easyVistaReference();
            List<String> problems = new ArrayList<>(evaluated.problems());
            Integer earlier = reference == null ? null : firstLine.putIfAbsent(reference, row.getLineNumber());
            if (earlier != null) {
                problems.add("The reference is already on line " + earlier + ".");
            }
            if (problems.isEmpty()) {
                valid.put(row, evaluated.data());
            } else {
                row.invalid(reference, problems);
                row.replaceValues(codec.write(values.withChangedFields(List.of())));
            }
        });
        Map<String, TicketImportPlan> plans = tickets.compare(valid.values());
        valid.forEach((row, data) -> {
            TicketImportPlan plan = plans.get(data.easyVistaReference());
            row.valid(data.easyVistaReference(), ImportChangeKind.valueOf(plan.kind().name()), plan.ticketId(),
                    plan.notices());
            row.replaceValues(codec.write(read.get(row).withChangedFields(plan.changedFields())));
        });
        job.previewed(valid.size(), read.size() - valid.size());
    }

    /** Only the name: browsers may send a path. */
    private static String fileName(String original) {
        String name = Objects.toString(original, "").replaceAll("\\p{Cntrl}", "");
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1).strip();
        if (name.isEmpty()) {
            throw new DomainRuleViolationException("The file has no name.");
        }
        if (name.length() > ImportJob.FILE_NAME_MAX) {
            throw new DomainRuleViolationException("The file name must have at most " + ImportJob.FILE_NAME_MAX
                    + " characters.");
        }
        return name;
    }

    private static String zone(String timeZone) {
        try {
            return ZoneId.of(timeZone.strip()).getId();
        } catch (DateTimeException unknown) {
            throw new DomainRuleViolationException("The time zone is not known (for example Europe/Lisbon).");
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
