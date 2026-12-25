package com.itsupport.commandcenter.knowledge.infrastructure;

import com.itsupport.commandcenter.knowledge.application.port.TicketInvestigationPort;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Tuple;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.query.NativeQuery;
import org.springframework.stereotype.Repository;

/**
 * Read-only lookup in {@code ticket_investigations}, a table the investigation module owns. Native
 * SQL with bound parameters only, in syntax shared by PostgreSQL and Oracle (ADR-005).
 */
@Repository
class JpaTicketInvestigationAdapter implements TicketInvestigationPort {

    private static final String LATEST = """
            SELECT i.symptoms, i.findings, i.root_cause, i.actions_taken
              FROM ticket_investigations i
             WHERE i.ticket_id = :ticketId
             ORDER BY i.created_at DESC, i.id DESC""";

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    @SuppressWarnings("unchecked")
    public Optional<InvestigationNotes> latest(UUID ticketId) {
        List<Tuple> rows = entityManager.createNativeQuery(LATEST, Tuple.class).unwrap(NativeQuery.class)
                .addScalar("symptoms", String.class)
                .addScalar("findings", String.class)
                .addScalar("root_cause", String.class)
                .addScalar("actions_taken", String.class)
                .setParameter("ticketId", ticketId, UUID.class)
                .setMaxResults(1)
                .getResultList();
        return rows.stream().findFirst().map(row -> new InvestigationNotes(row.get("symptoms", String.class),
                row.get("findings", String.class), row.get("root_cause", String.class),
                row.get("actions_taken", String.class)));
    }
}
