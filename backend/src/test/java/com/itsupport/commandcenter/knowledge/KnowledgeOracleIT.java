package com.itsupport.commandcenter.knowledge;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.oracle.OracleContainer;

/**
 * Knowledge articles on Oracle Free 23ai (compatibility database, ADR-003, ADR-013), with the
 * application's {@code oracle} profile. Runs only with the Maven profile {@code -Poracle-it}. The
 * container is this class's own, so nothing is cleaned up; the context closes with it.
 */
@Testcontainers
@EnabledIfSystemProperty(named = "oracle.it", matches = "true",
        disabledReason = "Oracle compatibility run only with ./mvnw verify -Poracle-it")
@ActiveProfiles({"test", "oracle"})
@DirtiesContext
class KnowledgeOracleIT extends AbstractKnowledgeIT {

    // Full image and 240 s for the reasons given in OracleMigrationIT.
    @Container
    static final OracleContainer ORACLE = new OracleContainer("gvenzl/oracle-free:23-faststart")
            .withStartupTimeoutSeconds(240)
            .withStartupTimeout(Duration.ofSeconds(240));

    /** The schema owner needs CTXAPP before Flyway creates the Oracle Text preferences. */
    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws SQLException {
        try (Connection system = DriverManager.getConnection(ORACLE.getJdbcUrl(), "system", ORACLE.getPassword());
                Statement statement = system.createStatement()) {
            statement.execute("GRANT CTXAPP TO " + ORACLE.getUsername());
        }
        registry.add("spring.datasource.url", ORACLE::getJdbcUrl);
        registry.add("spring.datasource.username", ORACLE::getUsername);
        registry.add("spring.datasource.password", ORACLE::getPassword);
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "4");
        registry.add("spring.datasource.hikari.minimum-idle", () -> "1");
    }
}
