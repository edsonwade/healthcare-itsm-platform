package com.itsupport.commandcenter.db;

import java.nio.ByteBuffer;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.oracle.OracleContainer;

/**
 * Flyway migrations on Oracle Free 23ai (compatibility database, ADR-003, ADR-013).
 * Runs only with the Maven profile {@code -Poracle-it}.
 */
@Testcontainers
@EnabledIfSystemProperty(named = "oracle.it", matches = "true",
        disabledReason = "Oracle compatibility run only with ./mvnw verify -Poracle-it")
class OracleMigrationIT extends AbstractMigrationIT {

    // The default 60 s is not enough for a cold database open on a 4-CPU Docker Desktop.
    // withStartupTimeout sets the timeout of the log wait strategy itself; withStartupTimeoutSeconds
    // alone left that wait at 60 s (startup failed after 64 s during TASK-005).
    // Full image, not "slim": the slim variants leave out Oracle Text (no CTXSYS, no CTXAPP role),
    // which the V7 CONTEXT indexes need (ORA-01919 with 23-slim-faststart during TASK-007).
    @Container
    static final OracleContainer ORACLE = new OracleContainer("gvenzl/oracle-free:23-faststart")
            .withStartupTimeoutSeconds(240)
            .withStartupTimeout(Duration.ofSeconds(240));

    @Override
    String vendor() {
        return "oracle";
    }

    @Override
    String jdbcUrl() {
        return ORACLE.getJdbcUrl();
    }

    @Override
    String dbUser() {
        return ORACLE.getUsername();
    }

    @Override
    String dbSecret() {
        return ORACLE.getPassword();
    }

    @Override
    void setUuid(PreparedStatement statement, int index, UUID value) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.BINARY);
        } else {
            ByteBuffer bytes = ByteBuffer.allocate(16);
            bytes.putLong(value.getMostSignificantBits());
            bytes.putLong(value.getLeastSignificantBits());
            statement.setBytes(index, bytes.array());
        }
    }

    @Override
    List<String> schemaIdentifiers(Connection connection) throws SQLException {
        // NOT NULL checks get system names (SYS_C...); Flyway's own table is excluded, and so are the
        // DR$<index>$<suffix> tables and indexes Oracle Text generates for CONTEXT indexes.
        return readStrings(connection, """
                SELECT table_name FROM user_tables
                 WHERE table_name <> 'flyway_schema_history' AND table_name NOT LIKE 'DR$%'
                UNION
                SELECT column_name FROM user_tab_columns
                 WHERE table_name <> 'flyway_schema_history' AND table_name NOT LIKE 'DR$%'
                UNION
                SELECT constraint_name FROM user_constraints
                 WHERE constraint_name NOT LIKE 'SYS%' AND table_name <> 'flyway_schema_history'
                   AND table_name NOT LIKE 'DR$%'
                UNION
                SELECT index_name FROM user_indexes
                 WHERE index_name NOT LIKE 'SYS%' AND table_name <> 'flyway_schema_history'
                   AND table_name NOT LIKE 'DR$%' AND index_name NOT LIKE 'DR$%'
                """);
    }

    /**
     * The schema owner needs CTXAPP (EXECUTE on CTX_DDL) to create the Oracle Text preferences of
     * V7; it is the only extra grant the oracle skill allows. Granted by the container's SYSTEM
     * account, which shares the container password.
     */
    @Override
    void prepareDatabase() throws SQLException {
        try (Connection system = DriverManager.getConnection(ORACLE.getJdbcUrl(), "system", ORACLE.getPassword());
                Statement statement = system.createStatement()) {
            statement.execute("GRANT CTXAPP TO " + ORACLE.getUsername());
        }
    }

    @Override
    List<String> fullTextIndexes(Connection connection) throws SQLException {
        return readStrings(connection, "SELECT LOWER(index_name) FROM user_indexes WHERE ityp_name = 'CONTEXT'");
    }

    // Column each CONTEXT index is declared on (its MULTI_COLUMN_DATASTORE covers the others).
    private static final Map<String, String> INDEXED_COLUMN = Map.of(
            "tickets", "subject",
            "ticket_investigations", "title",
            "ticket_resolutions", "summary",
            "knowledge_articles", "title");

    @Override
    long countFullTextMatches(Connection connection, String table, String word) throws SQLException {
        // table/column are fixed literals from the tests, never input; the search term is bound.
        String sql = "SELECT COUNT(*) FROM " + table + " WHERE CONTAINS(" + INDEXED_COLUMN.get(table) + ", ?) > 0";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, word);
            try (ResultSet rows = statement.executeQuery()) {
                rows.next();
                return rows.getLong(1);
            }
        }
    }

    @Override
    List<String> foreignKeysWithoutIndex(Connection connection) throws SQLException {
        return readStrings(connection, """
                SELECT cc.constraint_name FROM user_cons_columns cc
                  JOIN user_constraints c ON c.constraint_name = cc.constraint_name
                 WHERE c.constraint_type = 'R'
                   AND NOT EXISTS (SELECT 1 FROM user_ind_columns ic
                                    WHERE ic.table_name = cc.table_name
                                      AND ic.column_name = cc.column_name
                                      AND ic.column_position = 1)
                """);
    }

    @Override
    List<String> existingTables(Connection connection) throws SQLException {
        return readStrings(connection, "SELECT LOWER(table_name) FROM user_tables");
    }

    @Override
    List<String> foreignKeysWithDeleteCascade(Connection connection) throws SQLException {
        return readStrings(connection,
                "SELECT constraint_name FROM user_constraints WHERE constraint_type = 'R' AND delete_rule = 'CASCADE'");
    }
}
