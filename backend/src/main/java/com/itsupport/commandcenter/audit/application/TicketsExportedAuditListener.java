package com.itsupport.commandcenter.audit.application;

import com.itsupport.commandcenter.audit.domain.AuditLog;
import com.itsupport.commandcenter.audit.domain.AuditOutcome;
import com.itsupport.commandcenter.importexport.application.TicketsExported;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Writes one {@code audit_logs} row per export (SECURITY_ARCHITECTURE.md §7: exports audited), with the
 * count and nothing from the tickets. An import is already stored when it is audited; an export can
 * still be held back, so when its audit row cannot be written the export fails and no data leaves.
 */
@Component
public class TicketsExportedAuditListener {

    static final String ACTION = "TICKETS_EXPORTED";
    static final String ENTITY_TYPE = "TICKET";

    private final AuditLogWriter writer;
    private final ClientAddressPort clientAddress;
    private final UuidGenerator ids;

    public TicketsExportedAuditListener(AuditLogWriter writer, ClientAddressPort clientAddress, UuidGenerator ids) {
        this.writer = writer;
        this.clientAddress = clientAddress;
        this.ids = ids;
    }

    @EventListener
    public void on(TicketsExported event) {
        writer.append(AuditLog.record(ids.next(), event.at(), ACTION, AuditOutcome.SUCCESS)
                .withActor(event.actorId(), null)
                .withEntity(ENTITY_TYPE, null)
                .withIpAddress(clientAddress.currentClientAddress().orElse(null))
                .withSummary(event.fileType() + " export: " + event.tickets() + " tickets, "
                        + (event.filtered() ? "filtered." : "all that are not archived.")));
    }
}
