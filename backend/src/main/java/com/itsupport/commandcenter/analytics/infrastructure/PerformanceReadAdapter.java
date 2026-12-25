package com.itsupport.commandcenter.analytics.infrastructure;

import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort;
import com.itsupport.commandcenter.analytics.application.query.PerformanceQuery.ResolutionStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.hibernate.query.NativeQuery;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only SQL behind the performance figures, in syntax PostgreSQL and Oracle share (ADR-005).
 * Hibernate binds and reads the UUIDs, which the two store differently. Every value is a bound
 * parameter; the filters only add constant fragments.
 *
 * <p>Transactional because an unwrapped query used outside a transaction would keep its connection.
 */
@Repository
@Transactional(readOnly = true)
class PerformanceReadAdapter implements PerformanceReadPort {

    private static final String IN_FORCE =
            " NOT EXISTS (SELECT 1 FROM ticket_resolutions newer WHERE newer.supersedes_id = r.id)";

    private static final String RESOLVED_CYCLES = """
            SELECT t.id, c.cycle_number, t.priority_code, r.resolved_at, r.calendar_seconds, r.sla_outcome,
                   p.target_resolution_seconds, s.consumed_seconds,
                   (SELECT MIN(n.opened_at) FROM ticket_resolution_cycles n
                     WHERE n.ticket_id = c.ticket_id AND n.cycle_number > c.cycle_number) AS reopened_at
              FROM ticket_resolutions r
              JOIN ticket_resolution_cycles c ON c.id = r.cycle_id
              JOIN tickets t ON t.id = r.ticket_id
              LEFT JOIN sla_tracking s ON s.cycle_id = c.id
              LEFT JOIN sla_policies p ON p.id = s.policy_id
             WHERE""" + IN_FORCE;

    private static final String COUNT_RESOLVED = """
            SELECT COUNT(*) AS total
              FROM ticket_resolutions r
              JOIN tickets t ON t.id = r.ticket_id
             WHERE""" + IN_FORCE;

    private static final String BREACHED_AT = "COALESCE(s.breached_at, s.resolved_at)";

    private static final String BREACHES = """
            SELECT t.priority_code, COUNT(*) AS total
              FROM sla_tracking s
              JOIN tickets t ON t.id = s.ticket_id
             WHERE s.sla_state IN ('BREACHED', 'RESOLVED_OUTSIDE_SLA')""";

    private static final String REOPENED = """
            SELECT DISTINCT t.id
              FROM ticket_resolution_cycles c
              JOIN tickets t ON t.id = c.ticket_id
             WHERE c.cycle_number > 1""";

    private static final String SUBJECTS = "SELECT t.subject FROM tickets t WHERE 1 = 1";

    private static final String OPEN = """
            SELECT t.status, s.sla_state, COUNT(*) AS total
              FROM tickets t
              LEFT JOIN ticket_resolution_cycles c ON c.ticket_id = t.id AND c.closed_at IS NULL
              LEFT JOIN sla_tracking s ON s.cycle_id = c.id
             WHERE t.status NOT IN ('RESOLVED', 'ARCHIVED')""";

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public List<ResolvedCycle> resolvedCycles(TicketFilter filter, Instant from, Instant to) {
        return query(RESOLVED_CYCLES + within("r.resolved_at"), filter, from, to, "")
                .addScalar("id", UUID.class)
                .addScalar("cycle_number", Integer.class)
                .addScalar("priority_code", String.class)
                .addScalar("resolved_at", Instant.class)
                .addScalar("calendar_seconds", Long.class)
                .addScalar("sla_outcome", String.class)
                .addScalar("target_resolution_seconds", Long.class)
                .addScalar("consumed_seconds", Long.class)
                .addScalar("reopened_at", Instant.class)
                .getResultList().stream()
                .map(row -> new ResolvedCycle(row.get("id", UUID.class), row.get("cycle_number", Integer.class),
                        row.get("priority_code", String.class), row.get("resolved_at", Instant.class),
                        row.get("calendar_seconds", Long.class), row.get("sla_outcome", String.class),
                        row.get("target_resolution_seconds", Long.class), row.get("consumed_seconds", Long.class),
                        row.get("reopened_at", Instant.class)))
                .toList();
    }

    @Override
    public long countResolvedCycles(TicketFilter filter, Instant from, Instant to) {
        return query(COUNT_RESOLVED + within("r.resolved_at"), filter, from, to, "")
                .addScalar("total", Long.class).getSingleResult().get("total", Long.class);
    }

    @Override
    public Map<String, Long> breaches(TicketFilter filter, Instant from, Instant to) {
        return query(BREACHES + within(BREACHED_AT), filter, from, to, " GROUP BY t.priority_code")
                .addScalar("priority_code", String.class)
                .addScalar("total", Long.class)
                .getResultList().stream().collect(Collectors.toMap(row -> row.get("priority_code", String.class),
                        row -> row.get("total", Long.class)));
    }

    @Override
    public Set<UUID> reopenedTickets(TicketFilter filter, Instant from, Instant to) {
        return query(REOPENED + within("c.opened_at"), filter, from, to, "")
                .addScalar("id", UUID.class)
                .getResultList().stream().map(row -> row.get("id", UUID.class)).collect(Collectors.toSet());
    }

    @Override
    public List<String> receivedSubjects(TicketFilter filter, Instant from, Instant to) {
        return query(SUBJECTS + within("t.received_at"), filter, from, to, "")
                .addScalar("subject", String.class)
                .getResultList().stream().map(row -> row.get("subject", String.class)).toList();
    }

    @Override
    public List<OpenTickets> openTickets(TicketFilter filter) {
        return query(OPEN, filter, null, null, " GROUP BY t.status, s.sla_state")
                .addScalar("status", String.class)
                .addScalar("sla_state", String.class)
                .addScalar("total", Long.class)
                .getResultList().stream().map(row -> new OpenTickets(row.get("status", String.class),
                        row.get("sla_state", String.class), row.get("total", Long.class))).toList();
    }

    @Override
    public List<UUID> analystIds() {
        return ids(statement("SELECT id FROM analysts ORDER BY id"));
    }

    @Override
    public Optional<UUID> analystOfUser(UUID userId) {
        return ids(statement("SELECT id FROM analysts WHERE app_user_id = :userId")
                .setParameter("userId", userId, UUID.class)).stream().findFirst();
    }

    private static List<UUID> ids(NativeQuery<Tuple> query) {
        return query.addScalar("id", UUID.class).getResultList().stream().map(row -> row.get("id", UUID.class))
                .toList();
    }

    private static String within(String column) {
        return " AND " + column + " >= :fromAt AND " + column + " < :toAt";
    }

    @SuppressWarnings("unchecked")
    private NativeQuery<Tuple> statement(String sql) {
        return entityManager.createNativeQuery(sql, Tuple.class).unwrap(NativeQuery.class);
    }

    /** @param from {@code null} (with {@code to}) for a statement without a period */
    private NativeQuery<Tuple> query(String select, TicketFilter filter, Instant from, Instant to, String groupBy) {
        StringBuilder sql = new StringBuilder(select);
        if (!filter.priorities().isEmpty()) {
            sql.append(" AND t.priority_code IN (:priorities)");
        }
        if (filter.analystId() != null) {
            // The ticket's analyst; without one, whoever resolved it.
            sql.append(" AND (t.analyst_id = :analystId OR (t.analyst_id IS NULL AND EXISTS (SELECT 1"
                    + " FROM ticket_resolutions a WHERE a.ticket_id = t.id AND a.analyst_id = :analystId)))");
        }
        if (filter.categoryId() != null) {
            sql.append(" AND (t.category_id = :categoryId OR t.subcategory_id = :categoryId)");
        }
        if (filter.resolutionStatus() != null) {
            sql.append(" AND COALESCE(t.status_before_archive, t.status) ")
                    .append(filter.resolutionStatus() == ResolutionStatus.RESOLVED ? "=" : "<>").append(" 'RESOLVED'");
        }
        NativeQuery<Tuple> query = statement(sql.append(groupBy).toString());
        if (from != null) {
            query.setParameter("fromAt", from, Instant.class).setParameter("toAt", to, Instant.class);
        }
        if (!filter.priorities().isEmpty()) {
            query.setParameterList("priorities", filter.priorities(), String.class);
        }
        if (filter.analystId() != null) {
            query.setParameter("analystId", filter.analystId(), UUID.class);
        }
        if (filter.categoryId() != null) {
            query.setParameter("categoryId", filter.categoryId(), UUID.class);
        }
        return query;
    }
}
