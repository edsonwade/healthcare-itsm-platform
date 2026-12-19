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

    /** Points the Spring datasource at the container; use from a {@code @DynamicPropertySource}. */
    public static void registerDataSource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }
}
