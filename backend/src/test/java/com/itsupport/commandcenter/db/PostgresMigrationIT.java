package com.itsupport.commandcenter.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.UUID;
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
}
