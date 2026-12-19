package com.itsupport.commandcenter.audit.domain;

import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

/**
 * Append-only access to {@code audit_logs}: insert and read, nothing else. Deliberately not a
 * {@code JpaRepository}, so no delete or bulk-update method exists (DATABASE_ARCHITECTURE.md §9).
 */
public interface AuditLogRepository extends Repository<AuditLog, UUID> {

    AuditLog save(AuditLog entry);

    List<AuditLog> findByActorIdOrderByOccurredAtAsc(UUID actorId);

    List<AuditLog> findByActionOrderByOccurredAtAsc(String action);
}
