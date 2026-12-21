package com.itsupport.commandcenter.investigation.infrastructure;

import com.itsupport.commandcenter.investigation.application.port.InvestigationContextPort;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Read-only lookups in {@code ticket_resolution_cycles} and {@code analysts}, tables other modules
 * own. Native SQL with bound parameters only, in syntax shared by PostgreSQL and Oracle (ADR-005);
 * Hibernate binds the UUIDs as the entities store them on each vendor. The UUID read back is a
 * {@code UUID} on PostgreSQL and {@code RAW(16)} bytes on Oracle.
 */
@Repository
class JpaInvestigationContextAdapter implements InvestigationContextPort {

    /** Open cycle first (closed_at NULL), then the highest number. */
    private static final String CURRENT_CYCLE = """
            SELECT id FROM ticket_resolution_cycles
             WHERE ticket_id = :ticketId
             ORDER BY CASE WHEN closed_at IS NULL THEN 0 ELSE 1 END, cycle_number DESC
            """;

    private static final String ANALYST_OF_USER = "SELECT id FROM analysts WHERE app_user_id = :userId";

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Optional<UUID> currentCycleId(UUID ticketId) {
        return first(entityManager.createNativeQuery(CURRENT_CYCLE)
                .setParameter("ticketId", ticketId)
                .setMaxResults(1)
                .getResultList());
    }

    @Override
    public Optional<UUID> analystIdOfUser(UUID appUserId) {
        return first(entityManager.createNativeQuery(ANALYST_OF_USER)
                .setParameter("userId", appUserId)
                .setMaxResults(1)
                .getResultList());
    }

    private static Optional<UUID> first(List<?> rows) {
        return rows.isEmpty() ? Optional.empty() : Optional.ofNullable(uuid(rows.get(0)));
    }

    static UUID uuid(Object value) {
        if (value == null || value instanceof UUID) {
            return (UUID) value;
        }
        if (value instanceof byte[] bytes && bytes.length == 16) {
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            return new UUID(buffer.getLong(), buffer.getLong());
        }
        return UUID.fromString(value.toString());
    }
}
