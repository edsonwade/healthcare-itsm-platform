package com.itsupport.commandcenter.audit.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuditLogTest {

    private static final Instant AT = Instant.parse("2026-12-19T10:00:00Z");

    @Test
    void keepsTheGivenValues() {
        UUID actor = UUID.randomUUID();
        AuditLog entry = AuditLog.record(UUID.randomUUID(), AT, "AUTH_LOGIN_SUCCEEDED", AuditOutcome.SUCCESS)
                .withActor(actor, "chief")
                .withEntity("APP_USER", actor)
                .withIpAddress("2001:db8::1")
                .withSummary("Signed in.");

        assertThat(entry.getOccurredAt()).isEqualTo(AT);
        assertThat(entry.getAction()).isEqualTo("AUTH_LOGIN_SUCCEEDED");
        assertThat(entry.getOutcome()).isEqualTo(AuditOutcome.SUCCESS);
        assertThat(entry.getActorId()).isEqualTo(actor);
        assertThat(entry.getActorName()).isEqualTo("chief");
        assertThat(entry.getEntityType()).isEqualTo("APP_USER");
        assertThat(entry.getEntityId()).isEqualTo(actor);
        assertThat(entry.getIpAddress()).isEqualTo("2001:db8::1");
        assertThat(entry.getSummary()).isEqualTo("Signed in.");
    }

    @Test
    void removesControlCharactersAndCapsLengths() {
        AuditLog entry = AuditLog.record(UUID.randomUUID(), AT, "AUTH_LOGIN_FAILED", AuditOutcome.FAILURE)
                .withActor(null, "evil\r\nAUTH_LOGIN_SUCCEEDED\tadmin\u0000")
                .withSummary("x".repeat(AuditLog.MAX_SUMMARY + 50))
                .withIpAddress("   ");

        assertThat(entry.getActorName()).isEqualTo("evilAUTH_LOGIN_SUCCEEDEDadmin");
        assertThat(entry.getSummary()).hasSize(AuditLog.MAX_SUMMARY);
        assertThat(entry.getIpAddress()).isNull();
        assertThat(AuditLog.clean("y".repeat(300), AuditLog.MAX_ACTOR_NAME)).hasSize(AuditLog.MAX_ACTOR_NAME);
    }

    @Test
    void requiresActionOutcomeAndTime() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> AuditLog.record(id, AT, " \n ", AuditOutcome.SUCCESS))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AuditLog.record(id, null, "A", AuditOutcome.SUCCESS))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> AuditLog.record(id, AT, "A", null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void theRepositoryOffersNoDeleteOrUpdatePath() {
        assertThat(Arrays.stream(AuditLogRepository.class.getMethods()).map(Method::getName))
                .noneMatch(name -> name.startsWith("delete") || name.startsWith("update")
                        || name.startsWith("saveAll") || name.startsWith("flush"));
        assertThat(AuditLog.class.isAnnotationPresent(org.hibernate.annotations.Immutable.class)).isTrue();
    }
}
