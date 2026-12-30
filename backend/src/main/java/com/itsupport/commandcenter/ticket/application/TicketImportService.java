package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.catalog.application.CatalogQueryService;
import com.itsupport.commandcenter.shared.error.InvalidStateException;
import com.itsupport.commandcenter.ticket.application.CategoryNameMatcher.Match;
import com.itsupport.commandcenter.ticket.application.command.ChangeTicketStatusCommand;
import com.itsupport.commandcenter.ticket.application.command.RegisterTicketCommand;
import com.itsupport.commandcenter.ticket.domain.Ticket;
import com.itsupport.commandcenter.ticket.domain.TicketLifecycle;
import com.itsupport.commandcenter.ticket.domain.TicketRepository;
import com.itsupport.commandcenter.ticket.domain.TicketSourceDetails;
import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compares imported rows with the stored tickets and applies them (TASK-045). Owner only
 * (SECURITY_ARCHITECTURE.md: imports).
 *
 * <p>An import follows the same rules as a person: registration and every status change go through
 * {@link TicketCommandService}, so the history, the resolution cycles and the SLA clocks are written
 * as usual. A status the lifecycle does not allow is reported, never forced. A value the file does
 * not have never erases a stored one.
 */
@Service
@PreAuthorize("hasRole('OWNER')")
public class TicketImportService {

    private static final int LOOKUP_BATCH = 500;

    private final TicketRepository tickets;
    private final TicketCommandService commands;
    private final CatalogQueryService catalog;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public TicketImportService(TicketRepository tickets, TicketCommandService commands, CatalogQueryService catalog,
            ApplicationEventPublisher events, Clock clock) {
        this.tickets = tickets;
        this.commands = commands;
        this.catalog = catalog;
        this.events = events;
        this.clock = clock;
    }

    /** One row to apply; {@code expected} is what the owner saw in the preview. */
    public record Row(TicketImportData data, TicketImportKind expected) {
    }

    /**
     * @param applied  {@code false} when nothing was written: the row changes nothing, or it no longer
     *                 means what the preview said
     * @param outdated {@code true} in the second case
     */
    public record Result(UUID ticketId, boolean applied, boolean outdated) {
    }

    private record Comparison(TicketImportPlan plan, TicketStatus target, Match category) {
    }

    /**
     * What each row would do. Writes nothing.
     *
     * @param rows rows without {@link TicketImportData#problems()}, each reference once
     * @return the plan per reference
     */
    @Transactional(readOnly = true)
    public Map<String, TicketImportPlan> compare(Collection<TicketImportData> rows) {
        CategoryNameMatcher categories = categories();
        List<TicketImportData> all = List.copyOf(rows);
        Map<String, TicketImportPlan> plans = new LinkedHashMap<>();
        for (int from = 0; from < all.size(); from += LOOKUP_BATCH) {
            List<TicketImportData> batch = all.subList(from, Math.min(from + LOOKUP_BATCH, all.size()));
            Map<String, Ticket> stored = stored(batch);
            for (TicketImportData data : batch) {
                String reference = data.easyVistaReference();
                plans.put(reference, compare(data, stored.get(reference), categories).plan());
            }
        }
        return plans;
    }

    /**
     * Applies the rows in one transaction: all or none.
     *
     * @param source the file's name, recorded as the reason of the status changes
     * @return one result per row, in the same order
     */
    @Transactional
    public List<Result> apply(List<Row> rows, String source) {
        CategoryNameMatcher categories = categories();
        Map<String, Ticket> stored = stored(rows.stream().map(Row::data).toList());
        List<Result> results = new ArrayList<>(rows.size());
        for (Row row : rows) {
            Ticket ticket = stored.get(row.data().easyVistaReference());
            results.add(apply(row, ticket, compare(row.data(), ticket, categories), source));
        }
        return results;
    }

    private Result apply(Row row, Ticket ticket, Comparison comparison, String source) {
        TicketImportKind kind = comparison.plan().kind();
        if (kind == TicketImportKind.UNCHANGED) {
            return new Result(ticket.getId(), false, false);
        }
        if (kind != row.expected()) {
            return new Result(ticket == null ? null : ticket.getId(), false, true);
        }
        Ticket written = kind == TicketImportKind.NEW ? register(row.data(), comparison.category()) : ticket;
        if (kind != TicketImportKind.NEW) {
            update(written, row.data(), comparison);
        }
        if (comparison.target() != null) {
            commands.changeStatus(new ChangeTicketStatusCommand(written.getId(), written.getVersion(),
                    comparison.target(), reason(comparison.target(), source), null));
        }
        return new Result(written.getId(), true, false);
    }

    private Ticket register(TicketImportData data, Match category) {
        UUID id = commands.register(new RegisterTicketCommand(data.easyVistaReference(), data.subject(),
                data.priorityCode(), data.receivedAt(), null, null, data.requesterName(),
                category == null ? null : category.categoryId(),
                category == null ? null : category.subcategoryId(), List.of(), null, null)).id();
        Ticket ticket = tickets.findById(id)
                .orElseThrow(() -> new InvalidStateException("ticket.import.not-found", id));
        ticket.recordSource(merged(data, TicketSourceDetails.EMPTY));
        tickets.flush();
        return ticket;
    }

    private void update(Ticket ticket, TicketImportData data, Comparison comparison) {
        List<String> changed = comparison.plan().changedFields();
        if (changed.isEmpty() || changed.equals(List.of("status"))) {
            return;
        }
        ticket.correct(ticket.getEasyVistaReference(), data.subject(), data.priorityCode(), data.receivedAt());
        ticket.describe(ticket.getDescription(), ticket.getErrorMessage(),
                or(data.requesterName(), ticket.getRequesterName()), ticket.getAffectedApplication());
        if (changed.contains("category")) {
            ticket.classify(comparison.category().categoryId(), comparison.category().subcategoryId());
        }
        ticket.recordSource(merged(data, ticket.sourceDetails()));
        tickets.flush();
        events.publishEvent(new TicketUpdated(ticket.getId(), Instant.now(clock).truncatedTo(ChronoUnit.MICROS)));
    }

    private static Comparison compare(TicketImportData data, Ticket stored, CategoryNameMatcher categories) {
        List<String> notices = new ArrayList<>();
        Optional<Match> category = categories.match(data.categoryName());
        if (data.categoryName() != null && category.filter(Match::complete).isEmpty()) {
            notices.add("The category '" + data.categoryName() + "' is not in the catalog"
                    + (category.isEmpty() ? "; it is not applied." : "; only its first part is applied."));
        }
        TicketStatus wanted = data.status() == null ? null : TicketStatus.valueOf(data.status());
        if (stored == null) {
            TicketStatus target = wanted == TicketStatus.NEW ? null : wanted;
            if (wanted == TicketStatus.REOPENED) {
                notices.add("Reopened in EasyVista before it was known here: it is registered as NEW, because its "
                        + "earlier resolution is not recorded.");
                target = null;
            }
            return new Comparison(new TicketImportPlan(null, TicketImportKind.NEW, List.of(), notices), target,
                    category.orElse(null));
        }
        if (stored.getStatus() == TicketStatus.ARCHIVED) {
            return new Comparison(new TicketImportPlan(stored.getId(), TicketImportKind.UNCHANGED, List.of(),
                    List.of("The ticket is archived here: it is left as it is.")), null, null);
        }
        List<String> changed = changedFields(data, stored, category.orElse(null));
        TicketStatus target = move(stored.getStatus(), wanted, notices);
        if (target != null) {
            changed.add("status");
        }
        TicketImportKind kind = target == TicketStatus.REOPENED ? TicketImportKind.REOPENED
                : changed.isEmpty() ? TicketImportKind.UNCHANGED : TicketImportKind.CHANGED;
        return new Comparison(new TicketImportPlan(stored.getId(), kind, changed, notices), target,
                category.orElse(null));
    }

    private static List<String> changedFields(TicketImportData data, Ticket stored, Match category) {
        List<String> changed = new ArrayList<>();
        differs(changed, "subject", data.subject(), stored.getSubject());
        differs(changed, "priorityCode", data.priorityCode(), stored.getPriorityCode());
        differs(changed, "receivedAt", data.receivedAt(), stored.getReceivedAt());
        differs(changed, "requesterName", data.requesterName(), stored.getRequesterName());
        // A file that names only the category keeps the subcategory chosen here.
        if (category != null && (!category.categoryId().equals(stored.getCategoryId())
                || category.subcategoryId() != null
                        && !category.subcategoryId().equals(stored.getSubcategoryId()))) {
            changed.add("category");
        }
        TicketSourceDetails source = stored.sourceDetails();
        differs(changed, "requesterEmail", data.requesterEmail(), source.requesterEmail());
        differs(changed, "entityName", data.entityName(), source.entityName());
        differs(changed, "supportTechnician", data.supportTechnician(), source.supportTechnician());
        differs(changed, "delayState", data.delayState(), source.delayState());
        differs(changed, "releaseNumber", data.releaseNumber(), source.releaseNumber());
        differs(changed, "additionalInfo", data.additionalInfo(), source.additionalInfo());
        return changed;
    }

    /**
     * The status the ticket moves to, or null to keep it. TO_DO and WAITING are stages of this
     * application that EasyVista does not have, so its NEW and IN_PROGRESS do not undo them.
     */
    private static TicketStatus move(TicketStatus stored, TicketStatus wanted, List<String> notices) {
        if (wanted == null || wanted == stored
                || stored == TicketStatus.TO_DO && wanted == TicketStatus.NEW
                || stored == TicketStatus.WAITING && wanted == TicketStatus.IN_PROGRESS) {
            return null;
        }
        if (!TicketLifecycle.isAllowed(stored, wanted)) {
            notices.add("The file says " + wanted + ", but a ticket cannot move from " + stored + " to " + wanted
                    + ": the status stays " + stored + ".");
            return null;
        }
        return wanted;
    }

    private static String reason(TicketStatus target, String source) {
        return switch (target) {
            case RESOLVED -> "Resolved in EasyVista (import of " + source + ")";
            case REOPENED -> "Reopened in EasyVista (import of " + source + ")";
            default -> "Import of " + source;
        };
    }

    private static TicketSourceDetails merged(TicketImportData data, TicketSourceDetails stored) {
        return new TicketSourceDetails(or(data.requesterEmail(), stored.requesterEmail()),
                or(data.entityName(), stored.entityName()), or(data.supportTechnician(), stored.supportTechnician()),
                or(data.delayState(), stored.delayState()), or(data.releaseNumber(), stored.releaseNumber()),
                or(data.additionalInfo(), stored.additionalInfo()));
    }

    private static void differs(List<String> changed, String field, Object fromFile, Object stored) {
        if (fromFile != null && !Objects.equals(fromFile, stored)) {
            changed.add(field);
        }
    }

    private static String or(String fromFile, String stored) {
        return fromFile == null ? stored : fromFile;
    }

    private Map<String, Ticket> stored(List<TicketImportData> rows) {
        Map<String, Ticket> found = new LinkedHashMap<>();
        List<String> references = rows.stream().map(TicketImportData::easyVistaReference).toList();
        for (int from = 0; from < references.size(); from += LOOKUP_BATCH) {
            tickets.findAllByEasyvistaReferenceIn(
                            references.subList(from, Math.min(from + LOOKUP_BATCH, references.size())))
                    .forEach(ticket -> found.put(ticket.getEasyVistaReference().value(), ticket));
        }
        return found;
    }

    private CategoryNameMatcher categories() {
        return new CategoryNameMatcher(catalog.categoryTree(false));
    }
}
