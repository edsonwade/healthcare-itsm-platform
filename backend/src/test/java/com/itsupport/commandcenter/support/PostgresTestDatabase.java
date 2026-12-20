package com.itsupport.commandcenter.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * One PostgreSQL Testcontainer per test JVM for Spring tests that need the real schema
 * (ADR-013: never H2 or a shared database). Flyway migrates it when the Spring context starts.
 * Testcontainers' Ryuk container removes it when the JVM ends.
 */
public final class PostgresTestDatabase {

    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    private PostgresTestDatabase() {
    }

    /**
     * Points the Spring datasource at the container; use from a {@code @DynamicPropertySource}.
     *
     * <p>Spring caches one context per distinct test configuration and each keeps its connection
     * pool open, all against this one container (PostgreSQL default: 100 connections). Hikari's
     * default of 10 per context ran out once a 12th context existed ("too many clients already",
     * TASK-024), so test pools are kept small: no integration test needs more than a few.
     */
    public static void registerDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "4");
        registry.add("spring.datasource.hikari.minimum-idle", () -> "1");
    }
}
