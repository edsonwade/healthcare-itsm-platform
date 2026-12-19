package com.itsupport.commandcenter.audit.application;

import com.itsupport.commandcenter.audit.domain.AuditLog;
import com.itsupport.commandcenter.audit.domain.AuditLogRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inserts one audit row in its own transaction. Listeners run after the business transaction
 * committed, so the audit write needs a new one (and its failure cannot undo the business change).
 */
@Component
public class AuditLogWriter {

    private final AuditLogRepository auditLogs;

    public AuditLogWriter(AuditLogRepository auditLogs) {
        this.auditLogs = auditLogs;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public AuditLog append(AuditLog entry) {
        return auditLogs.save(entry);
    }
}
