package com.itsupport.commandcenter.audit.application;

import com.itsupport.commandcenter.audit.domain.AuditLog;
import com.itsupport.commandcenter.audit.domain.AuditOutcome;
import com.itsupport.commandcenter.identity.application.SecurityEvent;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Writes every authentication event of the identity module to {@code audit_logs} (ADR-019: login
 * success and failure, lock, refresh, refresh-token reuse, logout, password change).
 *
 * <p>Runs after the identity transaction committed; failed sign-ins are committed too (the failure
 * counter must be kept), so they are audited as well. The summary is a fixed sentence per event
 * type: nothing from the request body, no password, no token. A failing audit write is logged and
 * does not change the answer the user already got.
 */
@Component
public class SecurityEventAuditListener {

    static final String ENTITY_TYPE = "APP_USER";
    static final String ACTION_PREFIX = "AUTH_";

    private static final Logger LOG = LoggerFactory.getLogger(SecurityEventAuditListener.class);

    private final AuditLogWriter writer;
    private final ClientAddressPort clientAddress;
    private final UuidGenerator ids;

    public SecurityEventAuditListener(AuditLogWriter writer, ClientAddressPort clientAddress, UuidGenerator ids) {
        this.writer = writer;
        this.clientAddress = clientAddress;
        this.ids = ids;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void on(SecurityEvent event) {
        try {
            writer.append(toAuditLog(event));
        } catch (RuntimeException failed) {
            LOG.error("Security event {} could not be written to the audit log (user {})", event.type(),
                    event.userId(), failed);
        }
    }

    AuditLog toAuditLog(SecurityEvent event) {
        Description description = describe(event.type());
        AuditLog entry = AuditLog.record(ids.next(), event.occurredAt(), ACTION_PREFIX + event.type().name(),
                        description.outcome())
                .withActor(event.userId(), event.username())
                .withSummary(description.summary())
                .withIpAddress(clientAddress.currentClientAddress().orElse(null));
        if (event.userId() != null) {
            entry.withEntity(ENTITY_TYPE, event.userId());
        }
        return entry;
    }

    /** Outcome and fixed summary per event type; a new type fails compilation until described here. */
    static Description describe(SecurityEvent.Type type) {
        return switch (type) {
            case LOGIN_SUCCEEDED -> new Description(AuditOutcome.SUCCESS, "Signed in with username and password.");
            case LOGIN_FAILED -> new Description(AuditOutcome.FAILURE,
                    "Sign-in refused (unknown user, wrong password, locked or disabled account).");
            case ACCOUNT_LOCKED -> new Description(AuditOutcome.FAILURE,
                    "Account locked after repeated failed sign-ins; existing tokens revoked.");
            case TOKEN_REFRESHED -> new Description(AuditOutcome.SUCCESS,
                    "Session renewed: refresh token rotated, new access token issued.");
            case REFRESH_TOKEN_REUSE_DETECTED -> new Description(AuditOutcome.FAILURE,
                    "Reuse of an already rotated refresh token: token family revoked, all access tokens invalidated.");
            case LOGGED_OUT -> new Description(AuditOutcome.SUCCESS, "Signed out: refresh-token family revoked.");
            case PASSWORD_CHANGED -> new Description(AuditOutcome.SUCCESS,
                    "Password changed: every earlier token revoked.");
        };
    }

    record Description(AuditOutcome outcome, String summary) {
    }
}
