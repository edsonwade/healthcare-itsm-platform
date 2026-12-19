package com.itsupport.commandcenter.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Flyway migrations on PostgreSQL 16 (primary database, ADR-003). Runs in every ./mvnw verify. */
@Testcontainers
class PostgresMigrationIT extends AbstractMigrationIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Override
    String vendor() {
        return "postgresql";
    }

    @Override
    String jdbcUrl() {
        return POSTGRES.getJdbcUrl();
    }

    @Override
    String dbUser() {
        return POSTGRES.getUsername();
    }

    @Override
    String dbSecret() {
        return POSTGRES.getPassword();
    }

    @Override
    void setUuid(PreparedStatement statement, int index, UUID value) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.OTHER);
        } else {
            statement.setObject(index, value);
        }
    }

    @Override
    List<String> schemaIdentifiers(Connection connection) throws SQLException {
        return readStrings(connection, """
                SELECT table_name FROM information_schema.tables
                 WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'
                UNION
                SELECT column_name FROM information_schema.columns
                 WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'
                UNION
                SELECT c.conname FROM pg_constraint c
                  JOIN pg_class t ON t.oid = c.conrelid
                 WHERE c.connamespace = 'public'::regnamespace AND t.relname <> 'flyway_schema_history'
                UNION
                SELECT indexname FROM pg_indexes
                 WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history'
                """);
    }

    @Override
    List<String> foreignKeysWithoutIndex(Connection connection) throws SQLException {
        return readStrings(connection, """
                SELECT c.conname FROM pg_constraint c
                 WHERE c.contype = 'f' AND c.connamespace = 'public'::regnamespace
                   AND NOT EXISTS (SELECT 1 FROM pg_index i
                                    WHERE i.indrelid = c.conrelid AND i.indkey[0] = c.conkey[1])
                """);
    }

    @Override
    List<String> existingTables(Connection connection) throws SQLException {
        return readStrings(connection,
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'");
    }

    @Override
    List<String> foreignKeysWithDeleteCascade(Connection connection) throws SQLException {
        return readStrings(connection, """
                SELECT conname FROM pg_constraint
                 WHERE contype = 'f' AND connamespace = 'public'::regnamespace AND confdeltype = 'c'
                """);
    }

    @Override
    List<String> fullTextIndexes(Connection connection) throws SQLException {
        return readStrings(connection,
                "SELECT indexname FROM pg_indexes WHERE schemaname = 'public' AND indexdef LIKE '%USING gin%'");
    }

    @Override
    long countFullTextMatches(Connection connection, String table, String word) throws SQLException {
        // table is a fixed literal from the tests, never input; the search term is bound.
        try (PreparedStatement statement = connection.prepareStatement("SELECT COUNT(*) FROM " + table
                        + " WHERE search_vector @@ websearch_to_tsquery('simple', ?)")) {
            statement.setString(1, word);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
        }
    }

    @Test
    void trigramExtensionAndSimilarityIndexesExist() throws SQLException {
        try (Connection connection = connect()) {
            assertThat(readStrings(connection, "SELECT extname FROM pg_extension")).contains("pg_trgm");
            assertThat(fullTextIndexes(connection)).contains("ix_tickets_ev_ref_trgm", "ix_tickets_subject_trgm");
        }
    }
}
