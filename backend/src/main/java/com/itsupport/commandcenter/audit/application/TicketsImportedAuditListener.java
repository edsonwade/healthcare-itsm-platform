package com.itsupport.commandcenter.audit.application;

import com.itsupport.commandcenter.audit.domain.AuditLog;
import com.itsupport.commandcenter.audit.domain.AuditOutcome;
import com.itsupport.commandcenter.importexport.application.TicketsImported;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Writes one {@code audit_logs} row per confirmed import (SECURITY_STANDARDS.md: audit imports), with
 * its counts and nothing from the file. A failing audit write is logged and does not undo the import.
 */
@Component
public class TicketsImportedAuditListener {

    static final String ACTION = "TICKETS_IMPORTED";
    static final String ENTITY_TYPE = "IMPORT_JOB";

    private static final Logger LOG = LoggerFactory.getLogger(TicketsImportedAuditListener.class);

    private final AuditLogWriter writer;
    private final ClientAddressPort clientAddress;
    private final UuidGenerator ids;

    public TicketsImportedAuditListener(AuditLogWriter writer, ClientAddressPort clientAddress, UuidGenerator ids) {
        this.writer = writer;
        this.clientAddress = clientAddress;
        this.ids = ids;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(TicketsImported event) {
        try {
            writer.append(AuditLog.record(ids.next(), event.at(), ACTION,
                            event.completed() ? AuditOutcome.SUCCESS : AuditOutcome.FAILURE)
                    .withActor(event.actorId(), null)
                    .withEntity(ENTITY_TYPE, event.importJobId())
                    .withIpAddress(clientAddress.currentClientAddress().orElse(null))
                    .withSummary(event.fileType() + " import: " + event.newTickets() + " new, "
                            + event.reopenedTickets() + " reopened, " + event.changedTickets() + " changed, "
                            + event.skippedRows() + " skipped, " + event.failedRows() + " failed."));
        } catch (RuntimeException failed) {
            LOG.error("Import {} could not be written to the audit log", event.importJobId(), failed);
        }
    }
}
