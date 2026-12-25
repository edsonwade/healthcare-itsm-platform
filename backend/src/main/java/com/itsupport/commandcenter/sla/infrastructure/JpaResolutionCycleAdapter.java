package com.itsupport.commandcenter.sla.infrastructure;

import com.itsupport.commandcenter.sla.application.port.ResolutionCyclePort;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.query.NativeQuery;
import org.springframework.stereotype.Repository;

/**
 * Read-only lookup in {@code ticket_resolution_cycles}, a table the resolution module owns. Native
 * SQL with a bound parameter, in syntax shared by PostgreSQL and Oracle (ADR-005). The declared
 * column types make Hibernate read the UUID and the timestamp as the vendor stores them.
 */
@Repository
class JpaResolutionCycleAdapter implements ResolutionCyclePort {

    private static final String OPEN_CYCLE =
            "SELECT id, opened_at FROM ticket_resolution_cycles WHERE ticket_id = :ticketId AND closed_at IS NULL";

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    @SuppressWarnings("unchecked")
    public Optional<OpenCycle> openCycle(UUID ticketId) {
        NativeQuery<Tuple> query = entityManager.createNativeQuery(OPEN_CYCLE, Tuple.class).unwrap(NativeQuery.class);
        List<Tuple> rows = query
                .addScalar("id", UUID.class)
                .addScalar("opened_at", Instant.class)
                .setParameter("ticketId", ticketId)
                .getResultList();
        return rows.stream().findFirst()
                .map(row -> new OpenCycle(row.get("id", UUID.class), row.get("opened_at", Instant.class)));
    }
}
