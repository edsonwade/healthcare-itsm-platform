package com.itsupport.commandcenter.resolution.infrastructure;

import com.itsupport.commandcenter.resolution.application.port.ResolutionContextPort;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Read-only lookups in {@code sla_tracking} and {@code analysts}, tables other modules own. Native
 * SQL with bound parameters only, in syntax shared by PostgreSQL and Oracle (ADR-005). A native
 * query flushes the persistence context first, so it sees the SLA row the sla module changed in the
 * same transaction. Numbers come back as {@code Long} on PostgreSQL and {@code BigDecimal} on
 * Oracle; UUIDs as {@code UUID} or {@code RAW(16)} bytes.
 */
@Repository
class JpaResolutionContextAdapter implements ResolutionContextPort {

    private static final String SLA_OF_CYCLE =
            "SELECT sla_state, consumed_seconds, policy_id FROM sla_tracking WHERE cycle_id = :cycleId";

    private static final String ANALYST_OF_USER = "SELECT id FROM analysts WHERE app_user_id = :userId";

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Optional<CycleSla> slaOfCycle(UUID cycleId) {
        List<?> rows = entityManager.createNativeQuery(SLA_OF_CYCLE)
                .setParameter("cycleId", cycleId)
                .setMaxResults(1)
                .getResultList();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Object[] row = (Object[]) rows.get(0);
        return Optional.of(new CycleSla(row[0].toString(), ((Number) row[1]).longValue(), row[2] != null));
    }

    @Override
    public Optional<UUID> analystIdOfUser(UUID appUserId) {
        List<?> rows = entityManager.createNativeQuery(ANALYST_OF_USER)
                .setParameter("userId", appUserId)
                .setMaxResults(1)
                .getResultList();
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
