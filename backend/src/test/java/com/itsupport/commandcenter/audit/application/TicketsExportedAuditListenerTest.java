package com.itsupport.commandcenter.audit.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.itsupport.commandcenter.audit.domain.AuditLog;
import com.itsupport.commandcenter.importexport.application.TicketsExported;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** TASK-046: exports are audited, and an export that cannot be audited does not happen. */
class TicketsExportedAuditListenerTest {

    private static final Instant AT = Instant.parse("2026-12-22T10:00:00Z");

    private final AuditLogWriter writer = mock(AuditLogWriter.class);
    private final ClientAddressPort address = mock(ClientAddressPort.class);
    private final UuidGenerator ids = mock(UuidGenerator.class);
    private final TicketsExportedAuditListener listener = new TicketsExportedAuditListener(writer, address, ids);

    @BeforeEach
    void answers() {
        when(ids.next()).thenReturn(UUID.randomUUID());
        when(address.currentClientAddress()).thenReturn(Optional.of("192.0.2.1"));
    }

    @Test
    void shouldRecordWhoExportedHowMany() {
        UUID actor = UUID.randomUUID();
        listener.on(new TicketsExported(actor, "XLSX", 12, false, AT));

        ArgumentCaptor<AuditLog> entry = ArgumentCaptor.forClass(AuditLog.class);
        verify(writer).append(entry.capture());
        assertThat(entry.getValue().getAction()).isEqualTo("TICKETS_EXPORTED");
        assertThat(entry.getValue().getActorId()).isEqualTo(actor);
        assertThat(entry.getValue().getOccurredAt()).isEqualTo(AT);
        assertThat(entry.getValue().getIpAddress()).isEqualTo("192.0.2.1");
        assertThat(entry.getValue().getSummary()).isEqualTo("XLSX export: 12 tickets, all that are not archived.");
    }

    @Test
    void shouldStopTheExportWhenItCannotBeAudited() {
        when(writer.append(any())).thenThrow(new IllegalStateException("audit store down"));
        assertThatThrownBy(() -> listener.on(new TicketsExported(UUID.randomUUID(), "CSV", 1, true, AT)))
                .isInstanceOf(IllegalStateException.class);
    }
}
