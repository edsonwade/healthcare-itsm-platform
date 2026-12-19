package com.itsupport.commandcenter.audit.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.itsupport.commandcenter.audit.domain.AuditLog;
import com.itsupport.commandcenter.audit.domain.AuditOutcome;
import com.itsupport.commandcenter.identity.application.SecurityEvent;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SecurityEventAuditListenerTest {

    private static final Instant AT = Instant.parse("2026-12-19T10:00:00Z");

    private final AuditLogWriter writer = mock(AuditLogWriter.class);
    private final ClientAddressPort address = mock(ClientAddressPort.class);
    private final SecurityEventAuditListener listener = new SecurityEventAuditListener(writer, address,
            new UuidGenerator(Clock.fixed(AT, ZoneOffset.UTC)));

    @Test
    void everyEventTypeHasAnOutcomeAndAFixedSummary() {
        EnumSet<SecurityEvent.Type> failures = EnumSet.of(SecurityEvent.Type.LOGIN_FAILED,
                SecurityEvent.Type.ACCOUNT_LOCKED, SecurityEvent.Type.REFRESH_TOKEN_REUSE_DETECTED);
        for (SecurityEvent.Type type : SecurityEvent.Type.values()) {
            SecurityEventAuditListener.Description description = SecurityEventAuditListener.describe(type);
            assertThat(description.outcome())
                    .as(type.name())
                    .isEqualTo(failures.contains(type) ? AuditOutcome.FAILURE : AuditOutcome.SUCCESS);
            assertThat(description.summary()).as(type.name()).isNotBlank().hasSizeLessThan(AuditLog.MAX_SUMMARY);
        }
    }

    @Test
    void mapsALoginEventWithActorEntityAndClientAddress() {
        UUID user = UUID.randomUUID();
        when(address.currentClientAddress()).thenReturn(Optional.of("192.0.2.10"));

        AuditLog entry = listener.toAuditLog(
                new SecurityEvent(SecurityEvent.Type.LOGIN_SUCCEEDED, user, "chief", AT));

        assertThat(entry.getAction()).isEqualTo("AUTH_LOGIN_SUCCEEDED");
        assertThat(entry.getOutcome()).isEqualTo(AuditOutcome.SUCCESS);
        assertThat(entry.getOccurredAt()).isEqualTo(AT);
        assertThat(entry.getActorId()).isEqualTo(user);
        assertThat(entry.getActorName()).isEqualTo("chief");
        assertThat(entry.getEntityType()).isEqualTo("APP_USER");
        assertThat(entry.getEntityId()).isEqualTo(user);
        assertThat(entry.getIpAddress()).isEqualTo("192.0.2.10");
        assertThat(entry.getId().version()).isEqualTo(7);
    }

    @Test
    void anUnknownUserHasNoActorIdNorEntityAndTheSummaryNeverRepeatsTheInput() {
        when(address.currentClientAddress()).thenReturn(Optional.empty());

        AuditLog entry = listener.toAuditLog(
                new SecurityEvent(SecurityEvent.Type.LOGIN_FAILED, null, "nobody", AT));

        assertThat(entry.getOutcome()).isEqualTo(AuditOutcome.FAILURE);
        assertThat(entry.getActorId()).isNull();
        assertThat(entry.getActorName()).isEqualTo("nobody");
        assertThat(entry.getEntityType()).isNull();
        assertThat(entry.getIpAddress()).isNull();
        assertThat(entry.getSummary()).doesNotContain("nobody");
    }

    @Test
    void aFailingAuditWriteIsLoggedAndNotPropagated() {
        when(address.currentClientAddress()).thenReturn(Optional.empty());
        when(writer.append(any())).thenThrow(new IllegalStateException("database down"));

        listener.on(new SecurityEvent(SecurityEvent.Type.LOGGED_OUT, UUID.randomUUID(), null, AT));

        ArgumentCaptor<AuditLog> written = ArgumentCaptor.forClass(AuditLog.class);
        verify(writer).append(written.capture());
        assertThat(written.getValue().getAction()).isEqualTo("AUTH_LOGGED_OUT");
    }
}
