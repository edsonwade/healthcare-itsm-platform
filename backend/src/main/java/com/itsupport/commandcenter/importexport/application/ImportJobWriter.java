package com.itsupport.commandcenter.importexport.application;

import com.itsupport.commandcenter.importexport.application.port.UnitOfWork;
import com.itsupport.commandcenter.importexport.domain.DuplicateStrategy;
import com.itsupport.commandcenter.importexport.domain.ImportChangeKind;
import com.itsupport.commandcenter.importexport.domain.ImportJob;
import com.itsupport.commandcenter.importexport.domain.ImportJobRepository;
import com.itsupport.commandcenter.importexport.domain.ImportJobRow;
import com.itsupport.commandcenter.importexport.domain.ImportJobRowRepository;
import com.itsupport.commandcenter.importexport.domain.ImportJobRowRepository.Count;
import com.itsupport.commandcenter.importexport.domain.ImportRowStatus;
import com.itsupport.commandcenter.shared.error.InvalidStateException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.ticket.application.CurrentActor;
import com.itsupport.commandcenter.ticket.application.TicketImportKind;
import com.itsupport.commandcenter.ticket.application.TicketImportService;
import com.itsupport.commandcenter.ticket.application.TicketImportService.Result;
import com.itsupport.commandcenter.ticket.application.TicketImportService.Row;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** The steps of a confirmed import, each in its own transaction (DATABASE_ARCHITECTURE.md §7). */
@Component
@Transactional
class ImportJobWriter {

    /** Rows of a chunk whose entities are kept loaded at the same time. */
    private static final int ROWS_IN_MEMORY = 20;

    private final ImportJobRepository jobs;
    private final ImportJobRowRepository rows;
    private final ImportRowEvaluator evaluator;
    private final ImportRowCodec codec;
    private final TicketImportService tickets;
    private final CurrentActor actor;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final UnitOfWork unitOfWork;

    ImportJobWriter(ImportJobRepository jobs, ImportJobRowRepository rows, ImportRowEvaluator evaluator,
            ImportRowCodec codec, TicketImportService tickets, CurrentActor actor, ApplicationEventPublisher events,
            Clock clock, UnitOfWork unitOfWork) {
        this.jobs = jobs;
        this.rows = rows;
        this.evaluator = evaluator;
        this.codec = codec;
        this.tickets = tickets;
        this.actor = actor;
        this.events = events;
        this.clock = clock;
        this.unitOfWork = unitOfWork;
    }

    /** Marks the import as confirmed. @return the ids of the rows to import, in file order */
    public List<UUID> start(UUID jobId, DuplicateStrategy strategy) {
        job(jobId).start(strategy, now());
        return rows.findIds(jobId, ImportRowStatus.VALID);
    }

    /** Imports the rows and records their outcome: all of them or, if this throws, none. */
    public void importRows(UUID jobId, List<UUID> rowIds) {
        for (int from = 0; from < rowIds.size(); from += ROWS_IN_MEMORY) {
            importSome(jobId, rowIds.subList(from, Math.min(from + ROWS_IN_MEMORY, rowIds.size())));
            unitOfWork.flushAndClear();
        }
    }

    private void importSome(UUID jobId, List<UUID> rowIds) {
        ImportJob job = job(jobId);
        List<ImportJobRow> toApply = new ArrayList<>();
        List<Row> data = new ArrayList<>();
        int skipped = 0;
        for (ImportJobRow row : rows.findAllByIdInOrderByLineNumberAsc(rowIds)) {
            if (row.getChangeKind() == ImportChangeKind.UNCHANGED) {
                row.skipped("Nothing to change.");
                skipped++;
            } else if (row.getChangeKind() != ImportChangeKind.NEW
                    && job.getDuplicateStrategy() == DuplicateStrategy.SKIP) {
                row.skipped("The ticket already exists; existing tickets were left as they are.");
                skipped++;
            } else {
                toApply.add(row);
                data.add(new Row(evaluator.evaluate(codec.read(row)).data(),
                        TicketImportKind.valueOf(row.getChangeKind().name())));
            }
        }
        List<Result> results = data.isEmpty() ? List.of() : tickets.apply(data, job.getFileName());
        for (int i = 0; i < results.size(); i++) {
            Result result = results.get(i);
            if (result.applied()) {
                toApply.get(i).imported(result.ticketId());
            } else {
                toApply.get(i).skipped(result.outdated()
                        ? "The ticket changed after the preview: preview the file again." : "Nothing to change.");
                skipped++;
            }
        }
        job.progress(rowIds.size() - skipped, skipped);
    }

    public void fail(UUID rowId, String why) {
        rows.findById(rowId)
                .orElseThrow(() -> new InvalidStateException("import.row.not-found", rowId))
                .failed(why);
    }

    /** Closes the import and announces it. */
    public void finish(UUID jobId, boolean completed) {
        ImportJob job = job(jobId);
        Instant at = now();
        job.finish(completed, at);
        List<Count> counts = rows.count(jobId);
        events.publishEvent(new TicketsImported(jobId, actor.userId().orElse(job.getAppUserId()),
                job.getFileType().name(), completed, imported(counts, ImportChangeKind.NEW),
                imported(counts, ImportChangeKind.REOPENED), imported(counts, ImportChangeKind.CHANGED),
                job.getSkippedRows(),
                counts.stream().filter(count -> count.status() == ImportRowStatus.FAILED).mapToLong(Count::total).sum(),
                at));
    }

    private static long imported(List<Count> counts, ImportChangeKind kind) {
        return counts.stream().filter(count -> count.status() == ImportRowStatus.IMPORTED && count.kind() == kind)
                .mapToLong(Count::total).sum();
    }

    private ImportJob job(UUID id) {
        return jobs.findById(id).orElseThrow(() -> NotFoundException.of("Import", id));
    }

    private Instant now() {
        return Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
