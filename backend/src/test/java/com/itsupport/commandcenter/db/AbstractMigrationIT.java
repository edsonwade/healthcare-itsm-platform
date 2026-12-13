package com.itsupport.commandcenter.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;

/**
 * Runs the real Flyway migrations of one vendor against an empty database container and checks
 * the schema rules of DATABASE_ARCHITECTURE.md (naming, constraints, indexes, seed data).
 * Subclasses provide the container and the vendor-specific SQL and parameter binding.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class AbstractMigrationIT {

    static final List<String> EXPECTED_TABLES =
            List.of("app_users", "analysts", "ticket_priorities", "ticket_categories", "tags");

    private MigrateResult migrateResult;

    /** Flyway vendor folder: {@code postgresql} or {@code oracle}. */
    abstract String vendor();

    abstract String jdbcUrl();

    abstract String dbUser();

    abstract String dbSecret();

    /** Binds a UUID (or SQL NULL) in the vendor's column type. */
    abstract void setUuid(PreparedStatement statement, int index, UUID value) throws SQLException;

    /** Names of tables, columns, constraints and indexes created by the migrations. */
    abstract List<String> schemaIdentifiers(Connection connection) throws SQLException;

    /** Foreign keys whose column is not the leading column of any index. */
    abstract List<String> foreignKeysWithoutIndex(Connection connection) throws SQLException;

    /** Lower-case names of the application tables that exist. */
    abstract List<String> existingTables(Connection connection) throws SQLException;

    @BeforeAll
    void migrateEmptyDatabase() {
        migrateResult = Flyway.configure()
                .dataSource(jdbcUrl(), dbUser(), dbSecret())
                .locations("classpath:db/migration/common", "classpath:db/migration/" + vendor())
                .cleanDisabled(true)
                .load()
                .migrate();
    }

    Connection connect() throws SQLException {
        return DriverManager.getConnection(jdbcUrl(), dbUser(), dbSecret());
    }

    @Test
    void migratesEmptyDatabaseToLatestVersion() {
        assertThat(migrateResult.success).isTrue();
        assertThat(migrateResult.migrationsExecuted).isEqualTo(2);
        assertThat(migrateResult.targetSchemaVersion).isEqualTo("2");
    }

    @Test
    void createsAllIdentityAndCatalogTables() throws SQLException {
        try (Connection connection = connect()) {
            assertThat(existingTables(connection)).containsAll(EXPECTED_TABLES);
        }
    }

    @Test
    void identifiersFitOracleLimitAndAreSnakeCase() throws SQLException {
        try (Connection connection = connect()) {
            List<String> identifiers = schemaIdentifiers(connection);
            assertThat(identifiers).isNotEmpty();
            assertThat(identifiers).allSatisfy(name -> {
                assertThat(name.length()).as("length of %s", name).isLessThanOrEqualTo(30);
                assertThat(name.toLowerCase()).as("snake_case %s", name).matches("[a-z][a-z0-9_]*");
            });
        }
    }

    @Test
    void everyForeignKeyIsIndexed() throws SQLException {
        try (Connection connection = connect()) {
            assertThat(foreignKeysWithoutIndex(connection)).isEmpty();
        }
    }

    @Test
    void seedsTheFiveFixedPriorities() throws SQLException {
        List<String> codes = new ArrayList<>();
        try (Connection connection = connect();
                PreparedStatement statement =
                        connection.prepareStatement("SELECT code FROM ticket_priorities ORDER BY sort_order");
                ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                codes.add(rows.getString(1));
            }
        }
        assertThat(codes).containsExactly("P1", "P2", "P3", "P4", "P5");
    }

    @Test
    void rejectsUnknownPriorityCode() {
        assertThatThrownBy(() -> {
                    try (Connection connection = connect();
                            PreparedStatement statement = connection.prepareStatement(
                                    "UPDATE ticket_priorities SET code = 'P6' WHERE code = 'P5'")) {
                        statement.executeUpdate();
                    }
                })
                .isInstanceOf(SQLException.class);
    }

    @Test
    void acceptsValidUserAndRejectsDuplicateUsername() throws SQLException {
        String username = "user-" + UUID.randomUUID();
        try (Connection connection = connect()) {
            insertUser(connection, UUID.randomUUID(), username, "ANALYST");
            assertThatThrownBy(() -> insertUser(connection, UUID.randomUUID(), username, "VIEWER"))
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void rejectsUnknownRole() throws SQLException {
        try (Connection connection = connect()) {
            assertThatThrownBy(() ->
                            insertUser(connection, UUID.randomUUID(), "user-" + UUID.randomUUID(), "ADMIN"))
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void allowsAnalystWithoutAccountButOnlyOneAnalystPerAccount() throws SQLException {
        try (Connection connection = connect()) {
            insertAnalyst(connection, UUID.randomUUID(), null);
            insertAnalyst(connection, UUID.randomUUID(), null);

            UUID userId = UUID.randomUUID();
            insertUser(connection, userId, "user-" + UUID.randomUUID(), "ANALYST");
            insertAnalyst(connection, UUID.randomUUID(), userId);
            assertThatThrownBy(() -> insertAnalyst(connection, UUID.randomUUID(), userId))
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void rejectsAnalystLinkedToMissingUser() throws SQLException {
        try (Connection connection = connect()) {
            assertThatThrownBy(() -> insertAnalyst(connection, UUID.randomUUID(), UUID.randomUUID()))
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void categoryNamesAreUniquePerParentIgnoringCase() throws SQLException {
        String name = "Network " + UUID.randomUUID();
        try (Connection connection = connect()) {
            UUID parent = UUID.randomUUID();
            insertCategory(connection, parent, null, name);
            assertThatThrownBy(() -> insertCategory(connection, UUID.randomUUID(), null, name.toUpperCase()))
                    .as("duplicate top-level category")
                    .isInstanceOf(SQLException.class);

            insertCategory(connection, UUID.randomUUID(), parent, "VPN");
            assertThatThrownBy(() -> insertCategory(connection, UUID.randomUUID(), parent, "vpn"))
                    .as("duplicate subcategory under the same parent")
                    .isInstanceOf(SQLException.class);

            UUID otherParent = UUID.randomUUID();
            insertCategory(connection, otherParent, null, "Other " + UUID.randomUUID());
            insertCategory(connection, UUID.randomUUID(), otherParent, "VPN");
        }
    }

    @Test
    void rejectsCategoryThatIsItsOwnParentOrHasMissingParent() throws SQLException {
        try (Connection connection = connect()) {
            UUID id = UUID.randomUUID();
            assertThatThrownBy(() -> insertCategory(connection, id, id, "Self " + id))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertCategory(connection, UUID.randomUUID(), UUID.randomUUID(), "Orphan"))
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void tagNamesAreUniqueIgnoringCase() throws SQLException {
        String name = "tag-" + UUID.randomUUID();
        try (Connection connection = connect()) {
            insertTag(connection, UUID.randomUUID(), name);
            assertThatThrownBy(() -> insertTag(connection, UUID.randomUUID(), name.toUpperCase()))
                    .isInstanceOf(SQLException.class);
        }
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    private void insertUser(Connection connection, UUID id, String username, String role) throws SQLException {
        String sql = "INSERT INTO app_users (id, username, password_hash, display_name, role_code, time_zone,"
                + " is_enabled, is_pwd_change_req, failed_login_count, created_at, created_by, updated_at,"
                + " updated_by, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, id);
            statement.setString(2, username);
            statement.setString(3, "hash-placeholder");
            statement.setString(4, "Test User");
            statement.setString(5, role);
            statement.setString(6, "UTC");
            statement.setBoolean(7, true);
            statement.setBoolean(8, true);
            statement.setInt(9, 0);
            statement.setObject(10, now());
            statement.setString(11, "test");
            statement.setObject(12, now());
            statement.setString(13, "test");
            statement.setLong(14, 0L);
            statement.executeUpdate();
        }
    }

    private void insertAnalyst(Connection connection, UUID id, UUID appUserId) throws SQLException {
        String sql = "INSERT INTO analysts (id, app_user_id, full_name, email, team_name, is_active, created_at,"
                + " created_by, updated_at, updated_by, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, id);
            setUuid(statement, 2, appUserId);
            statement.setString(3, "Test Analyst");
            statement.setString(4, "analyst@example.test");
            statement.setString(5, "Service Desk");
            statement.setBoolean(6, true);
            statement.setObject(7, now());
            statement.setString(8, "test");
            statement.setObject(9, now());
            statement.setString(10, "test");
            statement.setLong(11, 0L);
            statement.executeUpdate();
        }
    }

    private void insertCategory(Connection connection, UUID id, UUID parentId, String name) throws SQLException {
        String sql = "INSERT INTO ticket_categories (id, parent_id, name, description, is_active, sort_order,"
                + " created_at, created_by, updated_at, updated_by, version)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, id);
            setUuid(statement, 2, parentId);
            statement.setString(3, name);
            statement.setString(4, null);
            statement.setBoolean(5, true);
            statement.setInt(6, 0);
            statement.setObject(7, now());
            statement.setString(8, "test");
            statement.setObject(9, now());
            statement.setString(10, "test");
            statement.setLong(11, 0L);
            statement.executeUpdate();
        }
    }

    private void insertTag(Connection connection, UUID id, String name) throws SQLException {
        String sql = "INSERT INTO tags (id, name, color_token, created_at, created_by, updated_at, updated_by,"
                + " version) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, id);
            statement.setString(2, name);
            statement.setString(3, null);
            statement.setObject(4, now());
            statement.setString(5, "test");
            statement.setObject(6, now());
            statement.setString(7, "test");
            statement.setLong(8, 0L);
            statement.executeUpdate();
        }
    }

    static List<String> readStrings(Connection connection, String sql) throws SQLException {
        List<String> values = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql);
                ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                values.add(rows.getString(1));
            }
        }
        return values;
    }
}
