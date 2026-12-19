package com.itsupport.commandcenter.analytics.infrastructure;

import com.itsupport.commandcenter.analytics.application.DashboardReadPort;
import java.nio.ByteBuffer;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Read-only SQL behind the dashboard. The statements use only syntax shared by PostgreSQL and
 * Oracle (ADR-005): no boolean literals, no date functions; months are bucketed in Java. Every
 * value is a bind parameter; the optional filters only add fixed SQL fragments.
 */
@Repository
class JdbcDashboardReadAdapter implements DashboardReadPort {

    private static final String TICKETS = """
            SELECT t.status, t.status_before_archive, t.received_at,
                   CASE WHEN EXISTS (SELECT 1 FROM ticket_resolution_cycles c
                                     WHERE c.ticket_id = t.id AND c.cycle_number > 1)
                        THEN 1 ELSE 0 END AS reopened,
                   cat.name AS category_name, sub.name AS subcategory_name
            FROM tickets t
            LEFT JOIN ticket_categories cat ON cat.id = t.category_id
            LEFT JOIN ticket_categories sub ON sub.id = t.subcategory_id
            WHERE 1 = 1""";

    private static final String RESOLUTIONS = """
            SELECT r.resolved_at, r.calendar_seconds, r.sla_outcome, r.summary
            FROM ticket_resolutions r
            JOIN tickets t ON t.id = r.ticket_id
            WHERE NOT EXISTS (SELECT 1 FROM ticket_resolutions n WHERE n.supersedes_id = r.id)""";

    private static final String SLA_RISKS = """
            SELECT t.id AS ticket_id, t.easyvista_reference, t.subject, t.priority_code,
                   s.sla_state, s.deadline_at
            FROM sla_tracking s
            JOIN ticket_resolution_cycles c ON c.id = s.cycle_id
            JOIN tickets t ON t.id = s.ticket_id
            WHERE c.closed_at IS NULL
              AND s.sla_state IN ('APPROACHING', 'CRITICAL', 'BREACHED')
              AND t.status <> 'ARCHIVED'""";

    private static final String SNAPSHOTS = """
            SELECT period_start, period_end, overall_score, sla_compliance_pct, avg_resolution_seconds,
                   resolved_count, reopened_count, computed_at
            FROM performance_snapshots
            WHERE analyst_id IS NULL AND period_type = 'MONTH'""";

    private final NamedParameterJdbcTemplate jdbc;

    JdbcDashboardReadAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<TicketRow> tickets(Criteria criteria) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = TICKETS + filters(criteria, "t.received_at", params);
        return jdbc.query(sql, params, (rs, row) -> new TicketRow(
                rs.getString("status"),
                rs.getString("status_before_archive"),
                instant(rs, "received_at"),
                rs.getInt("reopened") == 1,
                rs.getString("category_name"),
                rs.getString("subcategory_name")));
    }

    @Override
    public List<ResolutionRow> effectiveResolutions(Criteria criteria) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = RESOLUTIONS + filters(criteria, "r.resolved_at", params);
        return jdbc.query(sql, params, (rs, row) -> new ResolutionRow(
                instant(rs, "resolved_at"),
                rs.getLong("calendar_seconds"),
                rs.getString("sla_outcome"),
                rs.getString("summary")));
    }

    @Override
    public List<SlaRiskRow> openSlaRisks(Criteria criteria) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        String sql = SLA_RISKS + filters(criteria, "t.received_at", params);
        return jdbc.query(sql, params, (rs, row) -> new SlaRiskRow(
                uuid(rs, "ticket_id"),
                rs.getString("easyvista_reference"),
                rs.getString("subject"),
                rs.getString("priority_code"),
                rs.getString("sla_state"),
                instant(rs, "deadline_at")));
    }

    @Override
    public List<ScoreSnapshotRow> monthlySnapshots(LocalDate firstPeriodStart, LocalDate lastPeriodStart) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("first", firstPeriodStart)
                .addValue("last", lastPeriodStart);
        String sql = SNAPSHOTS + " AND period_start >= :first AND period_start <= :last ORDER BY period_start";
        return jdbc.query(sql, params, SNAPSHOT);
    }

    @Override
    public Optional<ScoreSnapshotRow> latestMonthlySnapshot(LocalDate periodStartOnOrBefore) {
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("last", periodStartOnOrBefore);
        String sql = SNAPSHOTS + " AND period_start <= :last ORDER BY period_start DESC FETCH FIRST 1 ROWS ONLY";
        return jdbc.query(sql, params, SNAPSHOT).stream().findFirst();
    }

    private static final RowMapper<ScoreSnapshotRow> SNAPSHOT = (rs, row) -> new ScoreSnapshotRow(
            rs.getObject("period_start", LocalDate.class),
            rs.getObject("period_end", LocalDate.class),
            rs.getBigDecimal("overall_score"),
            rs.getBigDecimal("sla_compliance_pct"),
            nullableLong(rs, "avg_resolution_seconds"),
            rs.getInt("resolved_count"),
            rs.getInt("reopened_count"),
            instant(rs, "computed_at"));

    /** Fixed fragments for the optional filters; the values go in as bind parameters. */
    private static String filters(Criteria criteria, String periodColumn, MapSqlParameterSource params) {
        StringBuilder sql = new StringBuilder();
        if (criteria.from() != null) {
            sql.append(" AND ").append(periodColumn).append(" >= :fromAt");
            params.addValue("fromAt", criteria.from().atOffset(ZoneOffset.UTC));
        }
        if (criteria.to() != null) {
            sql.append(" AND ").append(periodColumn).append(" < :toAt");
            params.addValue("toAt", criteria.to().atOffset(ZoneOffset.UTC));
        }
        if (!criteria.priorities().isEmpty()) {
            sql.append(" AND t.priority_code IN (:priorities)");
            params.addValue("priorities", List.copyOf(criteria.priorities()));
        }
        return sql.toString();
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    /** PostgreSQL returns {@code uuid}; Oracle stores it as {@code RAW(16)}. */
    private static UUID uuid(ResultSet rs, String column) throws SQLException {
        Object value = rs.getObject(column);
        if (value instanceof UUID id) {
            return id;
        }
        if (value instanceof byte[] bytes && bytes.length == 16) {
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            return new UUID(buffer.getLong(), buffer.getLong());
        }
        return value == null ? null : UUID.fromString(value.toString());
    }
}
