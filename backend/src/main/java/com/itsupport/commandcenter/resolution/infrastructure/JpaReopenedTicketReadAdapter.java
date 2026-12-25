package com.itsupport.commandcenter.resolution.infrastructure;

import com.itsupport.commandcenter.resolution.application.ReopenedTicketViews.InvestigationSummary;
import com.itsupport.commandcenter.resolution.application.ReopenedTicketViews.OriginalProblem;
import com.itsupport.commandcenter.resolution.application.ReopenedTicketViews.PreviousCycle;
import com.itsupport.commandcenter.resolution.application.ReopenedTicketViews.ReopenedTicketView;
import com.itsupport.commandcenter.resolution.application.ReopenedTicketViews.ResolutionSummary;
import com.itsupport.commandcenter.resolution.application.ReopenedTicketViews.SlaPerformance;
import com.itsupport.commandcenter.resolution.application.port.ReopenedTicketReadPort;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;
import org.hibernate.query.NativeQuery;
import org.springframework.stereotype.Repository;

/**
 * The reopened tickets page (Doc §3.7), read-only. It reads tables other modules own
 * ({@code tickets}, {@code ticket_investigations}, {@code sla_tracking}, {@code sla_policies}).
 * Native SQL with bound parameters only, in syntax shared by PostgreSQL and Oracle (ADR-005). Each
 * column's Java type is declared ({@code addScalar}), so Hibernate reads UUID, timestamp and long
 * text columns as the vendor stores them.
 *
 * <p>Two statements per page: the tickets with their previous cycle, then the investigations of the
 * cycles on that page.
 */
@Repository
class JpaReopenedTicketReadAdapter implements ReopenedTicketReadPort {

    /**
     * {@code c}: the cycle of the latest reopening; {@code p}: the one before it; {@code r}: the
     * resolution in force of {@code p}. Its filter sits in an inline view because a subquery in an
     * outer join condition is not portable.
     */
    private static final String REOPENED = """
            SELECT t.id AS ticket_id, t.easyvista_reference, t.priority_code, t.status, t.subject, t.description,
                   t.error_message, c.id AS cycle_id, c.cycle_number, c.reopen_reason, c.opened_at AS reopened_at,
                   p.id AS previous_id, p.cycle_number AS previous_number, p.opened_at AS previous_opened_at,
                   p.closed_at AS previous_closed_at,
                   r.id AS resolution_id, r.summary, r.root_cause, r.solution, r.resolved_at, r.resolved_by,
                   r.calendar_seconds,
                   s.sla_state, s.deadline_at, s.consumed_seconds, s.waiting_seconds, s.breached_at,
                   sp.target_resolution_seconds
              FROM ticket_resolution_cycles c
              JOIN tickets t ON t.id = c.ticket_id
              LEFT JOIN ticket_resolution_cycles p
                     ON p.ticket_id = c.ticket_id AND p.cycle_number = c.cycle_number - 1
              LEFT JOIN (SELECT e.* FROM ticket_resolutions e
                          WHERE NOT EXISTS (SELECT 1 FROM ticket_resolutions n WHERE n.supersedes_id = e.id)) r
                     ON r.cycle_id = p.id
              LEFT JOIN sla_tracking s ON s.cycle_id = p.id
              LEFT JOIN sla_policies sp ON sp.id = s.policy_id
             WHERE c.cycle_number > 1
               AND NOT EXISTS (SELECT 1 FROM ticket_resolution_cycles later
                                WHERE later.ticket_id = c.ticket_id AND later.cycle_number > c.cycle_number)
             ORDER BY c.opened_at DESC, c.id DESC""";

    private static final String COUNT =
            "SELECT COUNT(DISTINCT ticket_id) AS total FROM ticket_resolution_cycles WHERE cycle_number > 1";

    private static final String INVESTIGATIONS = """
            SELECT i.cycle_id, i.id, i.title, i.investigation_status, i.findings, i.root_cause, i.started_at,
                   i.completed_at
              FROM ticket_investigations i
             WHERE i.cycle_id IN (:cycleIds)
             ORDER BY i.created_at, i.id""";

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<ReopenedTicketView> reopened(long offset, int limit) {
        if (offset > Integer.MAX_VALUE) {
            return List.of();
        }
        List<Tuple> rows = query(REOPENED)
                .addScalar("ticket_id", UUID.class)
                .addScalar("easyvista_reference", String.class)
                .addScalar("priority_code", String.class)
                .addScalar("status", String.class)
                .addScalar("subject", String.class)
                .addScalar("description", String.class)
                .addScalar("error_message", String.class)
                .addScalar("cycle_id", UUID.class)
                .addScalar("cycle_number", Integer.class)
                .addScalar("reopen_reason", String.class)
                .addScalar("reopened_at", Instant.class)
                .addScalar("previous_id", UUID.class)
                .addScalar("previous_number", Integer.class)
                .addScalar("previous_opened_at", Instant.class)
                .addScalar("previous_closed_at", Instant.class)
                .addScalar("resolution_id", UUID.class)
                .addScalar("summary", String.class)
                .addScalar("root_cause", String.class)
                .addScalar("solution", String.class)
                .addScalar("resolved_at", Instant.class)
                .addScalar("resolved_by", String.class)
                .addScalar("calendar_seconds", Long.class)
                .addScalar("sla_state", String.class)
                .addScalar("deadline_at", Instant.class)
                .addScalar("consumed_seconds", Long.class)
                .addScalar("waiting_seconds", Long.class)
                .addScalar("breached_at", Instant.class)
                .addScalar("target_resolution_seconds", Long.class)
                .setFirstResult(Math.toIntExact(offset))
                .setMaxResults(limit)
                .getResultList();
        Map<UUID, InvestigationSummary> investigations = newestInvestigations(rows.stream()
                .flatMap(row -> Stream.of(id(row, "cycle_id"), id(row, "previous_id")))
                .filter(Objects::nonNull)
                .toList());
        return rows.stream().map(row -> view(row, investigations)).toList();
    }

    @Override
    public long countReopened() {
        return query(COUNT).addScalar("total", Long.class).getSingleResult().get("total", Long.class);
    }

    /** The newest investigation of each cycle: rows come oldest first, so the last one stays. */
    private Map<UUID, InvestigationSummary> newestInvestigations(List<UUID> cycleIds) {
        Map<UUID, InvestigationSummary> newest = new HashMap<>();
        if (cycleIds.isEmpty()) {
            return newest;
        }
        List<Tuple> rows = query(INVESTIGATIONS)
                .addScalar("cycle_id", UUID.class)
                .addScalar("id", UUID.class)
                .addScalar("title", String.class)
                .addScalar("investigation_status", String.class)
                .addScalar("findings", String.class)
                .addScalar("root_cause", String.class)
                .addScalar("started_at", Instant.class)
                .addScalar("completed_at", Instant.class)
                .setParameterList("cycleIds", cycleIds, UUID.class)
                .getResultList();
        for (Tuple row : rows) {
            newest.put(id(row, "cycle_id"), new InvestigationSummary(id(row, "id"), text(row, "title"),
                    text(row, "investigation_status"), text(row, "findings"), text(row, "root_cause"),
                    instant(row, "started_at"), instant(row, "completed_at")));
        }
        return newest;
    }

    @SuppressWarnings("unchecked")
    private NativeQuery<Tuple> query(String sql) {
        return entityManager.createNativeQuery(sql, Tuple.class).unwrap(NativeQuery.class);
    }

    private static ReopenedTicketView view(Tuple row, Map<UUID, InvestigationSummary> investigations) {
        UUID currentId = id(row, "cycle_id");
        UUID previousId = id(row, "previous_id");
        return new ReopenedTicketView(id(row, "ticket_id"), text(row, "easyvista_reference"),
                text(row, "priority_code"), text(row, "status"),
                new OriginalProblem(text(row, "subject"), text(row, "description"), text(row, "error_message")),
                row.get("cycle_number", Integer.class) - 1, text(row, "reopen_reason"), instant(row, "reopened_at"),
                currentId, previousId == null ? null : previousCycle(row, previousId),
                investigations.get(previousId), investigations.get(currentId));
    }

    private static PreviousCycle previousCycle(Tuple row, UUID id) {
        UUID resolutionId = id(row, "resolution_id");
        ResolutionSummary resolution = resolutionId == null ? null : new ResolutionSummary(resolutionId,
                text(row, "summary"), text(row, "root_cause"), text(row, "solution"), instant(row, "resolved_at"),
                text(row, "resolved_by"), number(row, "calendar_seconds"));
        String slaState = text(row, "sla_state");
        SlaPerformance sla = slaState == null ? null : new SlaPerformance(slaState,
                number(row, "target_resolution_seconds"), instant(row, "deadline_at"),
                number(row, "consumed_seconds"), number(row, "waiting_seconds"), instant(row, "breached_at"));
        return new PreviousCycle(id, row.get("previous_number", Integer.class), instant(row, "previous_opened_at"),
                instant(row, "previous_closed_at"), resolution, sla);
    }

    private static UUID id(Tuple row, String column) {
        return row.get(column, UUID.class);
    }

    private static String text(Tuple row, String column) {
        return row.get(column, String.class);
    }

    private static Instant instant(Tuple row, String column) {
        return row.get(column, Instant.class);
    }

    private static Long number(Tuple row, String column) {
        return row.get(column, Long.class);
    }
}
