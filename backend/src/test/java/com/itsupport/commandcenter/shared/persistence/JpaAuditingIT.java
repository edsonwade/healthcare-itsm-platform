package com.itsupport.commandcenter.shared.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.config.JpaConfig;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.support.MutableClock;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * JPA auditing on the real PostgreSQL schema migrated by Flyway (Hibernate {@code ddl-auto=validate}).
 * Each test runs in a transaction that is rolled back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({JpaConfig.class, JpaAuditingIT.TestClockConfig.class})
class JpaAuditingIT {

    /** Nanoseconds on purpose: the stored value keeps microseconds only. */
    private static final Instant START = Instant.parse("2026-12-13T10:15:30.123456789Z");
    private static final Instant START_MICROS = Instant.parse("2026-12-13T10:15:30.123456Z");

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfig {
        @Bean
        MutableClock clock() {
            return new MutableClock(START);
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
    }

    private final AuditedTestTagRepository tags;
    private final AppendOnlyTestRecordRepository records;
    private final EntityManager entityManager;
    private final MutableClock clock;
    private final UuidGenerator ids;

    @Autowired
    JpaAuditingIT(AuditedTestTagRepository tags, AppendOnlyTestRecordRepository records,
            EntityManager entityManager, MutableClock clock) {
        this.tags = tags;
        this.records = records;
        this.entityManager = entityManager;
        this.clock = clock;
        this.ids = new UuidGenerator(clock);
    }

    @BeforeEach
    void resetClock() {
        clock.set(START);
    }

    @Test
    void shouldFillCreatedAndUpdatedFieldsOnInsert() {
        UUID id = ids.next();

        tags.saveAndFlush(new AuditedTestTag(id, "vpn"));
        entityManager.clear();
        AuditedTestTag stored = tags.findById(id).orElseThrow();

        assertThat(stored.getCreatedAt()).isEqualTo(START_MICROS);
        assertThat(stored.getCreatedBy()).isEqualTo(JpaConfig.SYSTEM_AUDITOR);
        assertThat(stored.getUpdatedAt()).isEqualTo(START_MICROS);
        assertThat(stored.getUpdatedBy()).isEqualTo(JpaConfig.SYSTEM_AUDITOR);
        assertThat(stored.getVersion()).isZero();
    }

    @Test
    void shouldRefreshUpdatedFieldsAndVersionButKeepCreatedFieldsOnUpdate() {
        UUID id = ids.next();
        tags.saveAndFlush(new AuditedTestTag(id, "vpn"));
        entityManager.clear();

        clock.advance(Duration.ofMinutes(5));
        AuditedTestTag loaded = tags.findById(id).orElseThrow();
        loaded.rename("vpn-client");
        tags.saveAndFlush(loaded);
        entityManager.clear();
        AuditedTestTag stored = tags.findById(id).orElseThrow();

        assertThat(stored.getName()).isEqualTo("vpn-client");
        assertThat(stored.getCreatedAt()).isEqualTo(START_MICROS);
        assertThat(stored.getUpdatedAt()).isEqualTo(START_MICROS.plus(Duration.ofMinutes(5)));
        assertThat(stored.getUpdatedBy()).isEqualTo(JpaConfig.SYSTEM_AUDITOR);
        assertThat(stored.getVersion()).isEqualTo(1);
    }

    @Test
    void shouldFillCreatedFieldsOfAppendOnlyRecords() {
        UUID id = ids.next();

        records.saveAndFlush(new AppendOnlyTestRecord(id, START, "TEST_ACTION"));
        entityManager.clear();
        AppendOnlyTestRecord stored = records.findById(id).orElseThrow();

        assertThat(stored.getCreatedAt()).isEqualTo(START_MICROS);
        assertThat(stored.getCreatedBy()).isEqualTo(JpaConfig.SYSTEM_AUDITOR);
    }

    @Test
    void shouldTreatAssignedIdsAsNewUntilPersistedAndLoadedAsExisting() {
        AuditedTestTag tag = new AuditedTestTag(ids.next(), "printer");
        assertThat(tag.isNew()).isTrue();

        AuditedTestTag saved = tags.saveAndFlush(tag);
        entityManager.clear();
        AuditedTestTag loaded = tags.findById(tag.getId()).orElseThrow();

        assertThat(saved).isSameAs(tag);
        assertThat(saved.isNew()).isFalse();
        assertThat(loaded.isNew()).isFalse();
        assertThat(loaded).isEqualTo(tag).hasSameHashCodeAs(tag);
    }
}
