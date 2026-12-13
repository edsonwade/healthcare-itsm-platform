package com.itsupport.commandcenter.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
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

    static final List<String> EXPECTED_TABLES = List.of(
            "app_users", "analysts", "ticket_priorities", "ticket_categories", "tags",
            "tickets", "ticket_tags", "ticket_status_history", "ticket_comments", "ticket_attachments",
            "favorites",
            "ticket_resolution_cycles", "ticket_resolutions", "ticket_investigations",
            "ticket_investigation_sessions", "ticket_time_entries",
            "sla_calendars", "sla_calendar_working_hours", "sla_calendar_holidays", "sla_policies",
            "sla_tracking");

    static final int LATEST_VERSION = 5;

    /** Seeded by V2 (fixed P1-P5 rows); used as SLA policy targets in the tests. */
    static final UUID PRIORITY_P1 = UUID.fromString("01938f00-0000-7000-8000-000000000001");
    static final UUID PRIORITY_P2 = UUID.fromString("01938f00-0000-7000-8000-000000000002");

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

    /** Foreign keys declared with ON DELETE CASCADE (must be none: history is never deleted). */
    abstract List<String> foreignKeysWithDeleteCascade(Connection connection) throws SQLException;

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
        assertThat(migrateResult.migrationsExecuted).isEqualTo(LATEST_VERSION);
        assertThat(migrateResult.targetSchemaVersion).isEqualTo(String.valueOf(LATEST_VERSION));
    }

    @Test
    void createsAllExpectedTables() throws SQLException {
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

    @Test
    void noForeignKeyCascadesDeletes() throws SQLException {
        try (Connection connection = connect()) {
            assertThat(foreignKeysWithDeleteCascade(connection)).isEmpty();
        }
    }

    @Test
    void easyVistaReferenceIsUnique() throws SQLException {
        String reference = newReference();
        try (Connection connection = connect()) {
            insertTicket(connection, UUID.randomUUID(), reference, "NEW", "P3");
            assertThatThrownBy(() -> insertTicket(connection, UUID.randomUUID(), reference, "TO_DO", "P1"))
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void acceptsEveryLifecycleStatusAndPriority() throws SQLException {
        try (Connection connection = connect()) {
            for (String status : List.of("NEW", "TO_DO", "IN_PROGRESS", "WAITING", "RESOLVED", "REOPENED")) {
                for (String priority : List.of("P1", "P2", "P3", "P4", "P5")) {
                    insertTicket(connection, UUID.randomUUID(), newReference(), status, priority);
                }
            }
        }
    }

    @Test
    void rejectsUnknownTicketStatusOrPriority() throws SQLException {
        try (Connection connection = connect()) {
            assertThatThrownBy(() -> insertTicket(connection, UUID.randomUUID(), newReference(), "CLOSED", "P3"))
                    .as("unknown status")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertTicket(connection, UUID.randomUUID(), newReference(), "NEW", "P6"))
                    .as("unknown priority")
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void archivedTicketKeepsTheStatusToRestore() throws SQLException {
        try (Connection connection = connect()) {
            insertTicket(connection, UUID.randomUUID(), newReference(), "ARCHIVED", "P4", now(), "RESOLVED");
            assertThatThrownBy(() ->
                            insertTicket(connection, UUID.randomUUID(), newReference(), "ARCHIVED", "P4", null, null))
                    .as("archived without archive data")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertTicket(connection, UUID.randomUUID(), newReference(), "NEW", "P4", now(), "TO_DO"))
                    .as("archive data on an active ticket")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertTicket(
                            connection, UUID.randomUUID(), newReference(), "ARCHIVED", "P4", now(), "ARCHIVED"))
                    .as("ARCHIVED cannot be the status to restore")
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void ticketRejectsMissingCategoryAnalystOrSubcategoryWithoutCategory() throws SQLException {
        try (Connection connection = connect()) {
            UUID ticketId = UUID.randomUUID();
            insertTicket(connection, ticketId, newReference(), "NEW", "P2");
            assertThatThrownBy(() -> updateTicketReference(connection, ticketId, "category_id", UUID.randomUUID()))
                    .as("missing category")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> updateTicketReference(connection, ticketId, "analyst_id", UUID.randomUUID()))
                    .as("missing analyst")
                    .isInstanceOf(SQLException.class);

            UUID category = UUID.randomUUID();
            insertCategory(connection, category, null, "Ticket cat " + category);
            UUID subcategory = UUID.randomUUID();
            insertCategory(connection, subcategory, category, "Sub");
            assertThatThrownBy(() -> updateTicketReference(connection, ticketId, "subcategory_id", subcategory))
                    .as("subcategory without category")
                    .isInstanceOf(SQLException.class);
            updateTicketReference(connection, ticketId, "category_id", category);
            updateTicketReference(connection, ticketId, "subcategory_id", subcategory);
        }
    }

    @Test
    void statusHistoryRecordsOnlyRealChangesBetweenKnownStates() throws SQLException {
        try (Connection connection = connect()) {
            UUID ticketId = UUID.randomUUID();
            insertTicket(connection, ticketId, newReference(), "TO_DO", "P3");
            insertHistory(connection, ticketId, null, "NEW");
            insertHistory(connection, ticketId, "NEW", "TO_DO");
            assertThatThrownBy(() -> insertHistory(connection, ticketId, "TO_DO", "TO_DO"))
                    .as("previous equals new status")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertHistory(connection, ticketId, "TO_DO", "DONE"))
                    .as("unknown new status")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertHistory(connection, UUID.randomUUID(), null, "NEW"))
                    .as("history of a missing ticket")
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void ticketWithHistoryCannotBeDeleted() throws SQLException {
        try (Connection connection = connect()) {
            UUID ticketId = UUID.randomUUID();
            insertTicket(connection, ticketId, newReference(), "NEW", "P5");
            insertHistory(connection, ticketId, null, "NEW");
            assertThatThrownBy(() -> {
                        try (PreparedStatement statement =
                                connection.prepareStatement("DELETE FROM tickets WHERE id = ?")) {
                            setUuid(statement, 1, ticketId);
                            statement.executeUpdate();
                        }
                    })
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void tagIsLinkedOnceToATicketAndMustExist() throws SQLException {
        try (Connection connection = connect()) {
            UUID ticketId = UUID.randomUUID();
            insertTicket(connection, ticketId, newReference(), "NEW", "P3");
            UUID tagId = UUID.randomUUID();
            insertTag(connection, tagId, "tag-" + tagId);
            insertTicketTag(connection, ticketId, tagId);
            assertThatThrownBy(() -> insertTicketTag(connection, ticketId, tagId))
                    .as("duplicate link")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertTicketTag(connection, ticketId, UUID.randomUUID()))
                    .as("missing tag")
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void commentBelongsToAnExistingTicket() throws SQLException {
        try (Connection connection = connect()) {
            UUID ticketId = UUID.randomUUID();
            insertTicket(connection, ticketId, newReference(), "NEW", "P3");
            insertComment(connection, ticketId, "Checked the VPN client logs.");
            assertThatThrownBy(() -> insertComment(connection, UUID.randomUUID(), "Orphan comment"))
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void attachmentNeedsPositiveSizeSha256AndUniqueStorageKey() throws SQLException {
        String validSha = "a".repeat(64);
        try (Connection connection = connect()) {
            UUID ticketId = UUID.randomUUID();
            insertTicket(connection, ticketId, newReference(), "NEW", "P3");
            String key = "2026/12/" + UUID.randomUUID();
            insertAttachment(connection, ticketId, key, 1024L, validSha);
            assertThatThrownBy(() -> insertAttachment(connection, ticketId, key, 10L, validSha))
                    .as("duplicate storage key")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertAttachment(connection, ticketId, "2026/12/" + UUID.randomUUID(), 0L, validSha))
                    .as("empty file")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertAttachment(connection, ticketId, "2026/12/" + UUID.randomUUID(), 10L, "abc"))
                    .as("checksum is not SHA-256 hex")
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void favoriteTargetsExactlyOneItemOncePerUser() throws SQLException {
        try (Connection connection = connect()) {
            UUID userId = UUID.randomUUID();
            insertUser(connection, userId, "user-" + UUID.randomUUID(), "ANALYST");
            UUID ticketId = UUID.randomUUID();
            insertTicket(connection, ticketId, newReference(), "NEW", "P3");

            insertFavorite(connection, userId, ticketId, null);
            assertThatThrownBy(() -> insertFavorite(connection, userId, ticketId, null))
                    .as("same ticket twice")
                    .isInstanceOf(SQLException.class);

            UUID article = UUID.randomUUID();
            insertFavorite(connection, userId, null, article);
            insertFavorite(connection, userId, null, UUID.randomUUID());
            assertThatThrownBy(() -> insertFavorite(connection, userId, null, article))
                    .as("same article twice")
                    .isInstanceOf(SQLException.class);

            assertThatThrownBy(() -> insertFavorite(connection, userId, null, null))
                    .as("no target")
                    .isInstanceOf(SQLException.class);
            UUID otherTicket = UUID.randomUUID();
            insertTicket(connection, otherTicket, newReference(), "NEW", "P3");
            assertThatThrownBy(() -> insertFavorite(connection, userId, otherTicket, UUID.randomUUID()))
                    .as("two targets")
                    .isInstanceOf(SQLException.class);
        }
    }

    // ---- V4: resolution cycles, resolutions, investigations, time entries ----

    @Test
    void ticketHasAtMostOneOpenResolutionCycle() throws SQLException {
        try (Connection connection = connect()) {
            UUID ticketId = newTicket(connection);
            UUID first = UUID.randomUUID();
            insertCycle(connection, first, ticketId, 1, null);
            assertThatThrownBy(() -> insertCycle(connection, UUID.randomUUID(), ticketId, 2, "Fault came back"))
                    .as("second open cycle")
                    .isInstanceOf(SQLException.class);

            closeCycle(connection, first);
            insertCycle(connection, UUID.randomUUID(), ticketId, 2, "Fault came back");
            assertThatThrownBy(() -> insertCycle(connection, UUID.randomUUID(), ticketId, 2, "Again"))
                    .as("duplicate cycle number")
                    .isInstanceOf(SQLException.class);

            // Other tickets are independent: each may have its own open cycle.
            insertCycle(connection, UUID.randomUUID(), newTicket(connection), 1, null);
        }
    }

    @Test
    void reopenedCycleRequiresReasonAndFirstCycleHasNone() throws SQLException {
        try (Connection connection = connect()) {
            UUID ticketId = newTicket(connection);
            assertThatThrownBy(() -> insertCycle(connection, UUID.randomUUID(), ticketId, 1, "Not a reopening"))
                    .as("first cycle with reason")
                    .isInstanceOf(SQLException.class);
            UUID first = UUID.randomUUID();
            insertCycle(connection, first, ticketId, 1, null);
            closeCycle(connection, first);
            assertThatThrownBy(() -> insertCycle(connection, UUID.randomUUID(), ticketId, 2, null))
                    .as("reopened cycle without reason")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertCycle(connection, UUID.randomUUID(), ticketId, 0, null))
                    .as("cycle number 0")
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void resolutionsAreCorrectedBySupersedingRowsOnly() throws SQLException {
        try (Connection connection = connect()) {
            UUID ticketId = newTicket(connection);
            UUID cycleId = UUID.randomUUID();
            insertCycle(connection, cycleId, ticketId, 1, null);

            UUID original = UUID.randomUUID();
            insertResolution(connection, original, cycleId, ticketId, null, 3600L, "RESOLVED_WITHIN_SLA");
            insertResolution(connection, UUID.randomUUID(), cycleId, ticketId, original, 3600L, "NOT_CONFIGURED");
            assertThatThrownBy(() -> insertResolution(
                            connection, UUID.randomUUID(), cycleId, ticketId, original, 3600L, "RESOLVED_WITHIN_SLA"))
                    .as("resolution superseded twice")
                    .isInstanceOf(SQLException.class);
            UUID self = UUID.randomUUID();
            assertThatThrownBy(() ->
                            insertResolution(connection, self, cycleId, ticketId, self, 10L, "RESOLVED_WITHIN_SLA"))
                    .as("resolution superseding itself")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertResolution(
                            connection, UUID.randomUUID(), cycleId, ticketId, null, -1L, "RESOLVED_WITHIN_SLA"))
                    .as("negative duration")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertResolution(connection, UUID.randomUUID(), cycleId, ticketId, null, 10L, "BREACHED"))
                    .as("open-cycle state is not a resolution outcome")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertResolution(
                            connection, UUID.randomUUID(), UUID.randomUUID(), ticketId, null, 10L, "NOT_CONFIGURED"))
                    .as("missing cycle")
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void userHasAtMostOneRunningInvestigationSession() throws SQLException {
        try (Connection connection = connect()) {
            UUID userId = UUID.randomUUID();
            insertUser(connection, userId, "user-" + UUID.randomUUID(), "ANALYST");
            UUID investigationId = newInvestigation(connection);
            OffsetDateTime start = now().minusHours(2);

            insertSession(connection, investigationId, userId, start, start.plusMinutes(30), "PAUSED");
            insertSession(connection, investigationId, userId, start.plusMinutes(40), null, null);
            assertThatThrownBy(() -> insertSession(connection, newInvestigation(connection), userId, now(), null, null))
                    .as("second running session of the same user")
                    .isInstanceOf(SQLException.class);

            UUID otherUser = UUID.randomUUID();
            insertUser(connection, otherUser, "user-" + UUID.randomUUID(), "ANALYST");
            insertSession(connection, investigationId, otherUser, now(), null, null);
        }
    }

    @Test
    void investigationSessionIntervalsAreConsistent() throws SQLException {
        try (Connection connection = connect()) {
            UUID userId = UUID.randomUUID();
            insertUser(connection, userId, "user-" + UUID.randomUUID(), "ANALYST");
            UUID investigationId = newInvestigation(connection);
            OffsetDateTime start = now().minusHours(1);
            assertThatThrownBy(() ->
                            insertSession(connection, investigationId, userId, start, start.minusSeconds(1), "STOPPED"))
                    .as("stopped before started")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertSession(connection, investigationId, userId, start, start.plusMinutes(5), null))
                    .as("stopped without end kind")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertSession(connection, investigationId, userId, start, start.plusMinutes(5), "ENDED"))
                    .as("unknown end kind")
                    .isInstanceOf(SQLException.class);
            insertSession(connection, investigationId, userId, start, start.plusMinutes(5), "STOPPED");
        }
    }

    @Test
    void ticketIsInOneKanbanStageAtATime() throws SQLException {
        try (Connection connection = connect()) {
            UUID ticketId = newTicket(connection);
            OffsetDateTime entered = now().minusHours(3);
            insertTimeEntry(connection, ticketId, "NEW", entered, entered.plusMinutes(10), 600L);
            insertTimeEntry(connection, ticketId, "TO_DO", entered.plusMinutes(10), null, null);
            assertThatThrownBy(() -> insertTimeEntry(connection, ticketId, "IN_PROGRESS", now(), null, null))
                    .as("second open stage")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertTimeEntry(
                            connection, ticketId, "WAITING", entered, entered.minusSeconds(1), 0L))
                    .as("exited before entered")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertTimeEntry(
                            connection, ticketId, "WAITING", entered, entered.plusMinutes(1), null))
                    .as("closed entry without duration")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertTimeEntry(
                            connection, ticketId, "DONE", entered, entered.plusMinutes(1), 60L))
                    .as("unknown stage")
                    .isInstanceOf(SQLException.class);
        }
    }

    // ---- V5: SLA calendars, policies, tracking ----

    @Test
    void migrationsSeedNoSlaPoliciesCalendarsOrTracking() throws SQLException {
        try (Connection connection = connect()) {
            for (String table : List.of("sla_policies", "sla_calendars", "sla_calendar_working_hours",
                    "sla_calendar_holidays", "sla_tracking")) {
                // Rows written by these tests use created_by = 'test'; anything else came from a migration.
                assertThat(readStrings(connection,
                                "SELECT COUNT(*) FROM " + table + " WHERE created_by <> 'test'"))
                        .as("rows seeded into %s", table)
                        .containsExactly("0");
            }
        }
    }

    @Test
    void slaPolicyPercentagesTargetsAndModeAreChecked() throws SQLException {
        try (Connection connection = connect()) {
            UUID calendar = newCalendar(connection);
            insertPolicy(connection, PRIORITY_P1, calendar, "BUSINESS", 14400L, 75, 90, "50,75,100", false);
            insertPolicy(connection, PRIORITY_P1, calendar, "BUSINESS", 14400L, 99, 100, null, false);

            assertThatThrownBy(() ->
                            insertPolicy(connection, PRIORITY_P1, calendar, "BUSINESS", 14400L, 90, 90, null, false))
                    .as("warning equal to critical")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertPolicy(connection, PRIORITY_P1, calendar, "BUSINESS", 14400L, 95, 90, null, false))
                    .as("warning above critical")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertPolicy(connection, PRIORITY_P1, calendar, "BUSINESS", 14400L, 75, 101, null, false))
                    .as("critical above 100")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertPolicy(connection, PRIORITY_P1, calendar, "BUSINESS", 14400L, 0, 90, null, false))
                    .as("warning 0")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertPolicy(connection, PRIORITY_P1, calendar, "BUSINESS", 0L, 75, 90, null, false))
                    .as("resolution target 0")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertPolicy(connection, PRIORITY_P1, null, "BUSINESS", 14400L, 75, 90, null, false))
                    .as("business mode without calendar")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertPolicy(connection, PRIORITY_P1, calendar, "HYBRID", 14400L, 75, 90, null, false))
                    .as("unknown timing mode")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertPolicy(connection, PRIORITY_P1, calendar, "BUSINESS", 14400L, 75, 90, "50;75", false))
                    .as("escalation list not comma-separated numbers")
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void onlyOneActivePolicyPerPriorityAndCalendar() throws SQLException {
        try (Connection connection = connect()) {
            UUID calendar = newCalendar(connection);
            insertPolicy(connection, PRIORITY_P1, calendar, "BUSINESS", 7200L, 75, 90, null, true);
            assertThatThrownBy(() ->
                            insertPolicy(connection, PRIORITY_P1, calendar, "BUSINESS", 3600L, 75, 90, null, true))
                    .as("second active version")
                    .isInstanceOf(SQLException.class);
            insertPolicy(connection, PRIORITY_P1, calendar, "BUSINESS", 3600L, 75, 90, null, false);
            insertPolicy(connection, PRIORITY_P1, newCalendar(connection), "BUSINESS", 3600L, 75, 90, null, true);

            insertPolicy(connection, PRIORITY_P2, null, "CALENDAR", 3600L, 75, 90, null, true);
            assertThatThrownBy(() ->
                            insertPolicy(connection, PRIORITY_P2, null, "CALENDAR", 1800L, 75, 90, null, true))
                    .as("second active calendar-mode policy without calendar")
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void calendarWorkingHoursHolidaysAndDefaultAreChecked() throws SQLException {
        try (Connection connection = connect()) {
            UUID calendar = newCalendar(connection);
            insertWorkingHours(connection, calendar, 1, 9 * 3600, 13 * 3600);
            insertWorkingHours(connection, calendar, 1, 14 * 3600, 18 * 3600);
            insertWorkingHours(connection, calendar, 7, 0, 86400);
            assertThatThrownBy(() -> insertWorkingHours(connection, calendar, 8, 0, 3600))
                    .as("day 8")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertWorkingHours(connection, calendar, 2, 3600, 3600))
                    .as("empty interval")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertWorkingHours(connection, calendar, 2, 0, 86401))
                    .as("interval past midnight")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertWorkingHours(connection, calendar, 1, 9 * 3600, 10 * 3600))
                    .as("same start twice on a day")
                    .isInstanceOf(SQLException.class);

            LocalDate christmas = LocalDate.of(2026, 12, 25);
            insertHoliday(connection, calendar, christmas);
            assertThatThrownBy(() -> insertHoliday(connection, calendar, christmas))
                    .as("same holiday twice")
                    .isInstanceOf(SQLException.class);

            String name = "Calendar " + UUID.randomUUID();
            insertCalendar(connection, UUID.randomUUID(), name, false);
            assertThatThrownBy(() -> insertCalendar(connection, UUID.randomUUID(), name.toLowerCase(), false))
                    .as("calendar name case-insensitive duplicate")
                    .isInstanceOf(SQLException.class);

            insertCalendar(connection, UUID.randomUUID(), "Default " + UUID.randomUUID(), true);
            assertThatThrownBy(() -> insertCalendar(connection, UUID.randomUUID(), "Default " + UUID.randomUUID(), true))
                    .as("second default calendar")
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void slaTrackingIsOnePerCycleAndMatchesPolicyAndState() throws SQLException {
        try (Connection connection = connect()) {
            UUID ticketId = newTicket(connection);
            UUID cycleId = UUID.randomUUID();
            insertCycle(connection, cycleId, ticketId, 1, null);
            UUID policy = insertPolicy(
                    connection, PRIORITY_P1, newCalendar(connection), "BUSINESS", 7200L, 75, 90, null, false);

            assertThatThrownBy(() -> insertTracking(connection, cycleId, ticketId, null, "WITHIN_SLA", 0L, null))
                    .as("state without policy")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertTracking(connection, cycleId, ticketId, policy, "NOT_CONFIGURED", 0L, null))
                    .as("NOT_CONFIGURED with a policy")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertTracking(connection, cycleId, ticketId, policy, "LATE", 0L, null))
                    .as("unknown state")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> insertTracking(connection, cycleId, ticketId, policy, "WITHIN_SLA", -1L, null))
                    .as("negative consumed seconds")
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() ->
                            insertTracking(connection, cycleId, ticketId, policy, "RESOLVED_WITHIN_SLA", 60L, null))
                    .as("resolved state without resolved_at")
                    .isInstanceOf(SQLException.class);

            insertTracking(connection, cycleId, ticketId, policy, "WITHIN_SLA", 0L, null);
            assertThatThrownBy(() -> insertTracking(connection, cycleId, ticketId, null, "NOT_CONFIGURED", 0L, null))
                    .as("second tracking row for the same cycle")
                    .isInstanceOf(SQLException.class);

            UUID unconfiguredCycle = UUID.randomUUID();
            insertCycle(connection, unconfiguredCycle, newTicket(connection), 1, null);
            insertTracking(connection, unconfiguredCycle, ticketId, null, "NOT_CONFIGURED", 0L, null);
        }
    }

    private UUID newTicket(Connection connection) throws SQLException {
        UUID id = UUID.randomUUID();
        insertTicket(connection, id, newReference(), "NEW", "P3");
        return id;
    }

    private UUID newInvestigation(Connection connection) throws SQLException {
        UUID ticketId = newTicket(connection);
        UUID cycleId = UUID.randomUUID();
        insertCycle(connection, cycleId, ticketId, 1, null);
        UUID id = UUID.randomUUID();
        String sql = "INSERT INTO ticket_investigations (id, ticket_id, cycle_id, title, investigation_status,"
                + " created_at, created_by, updated_at, updated_by, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, id);
            setUuid(statement, 2, ticketId);
            setUuid(statement, 3, cycleId);
            statement.setString(4, "VPN error 809");
            statement.setString(5, "OPEN");
            statement.setObject(6, now());
            statement.setString(7, "test");
            statement.setObject(8, now());
            statement.setString(9, "test");
            statement.setLong(10, 0L);
            statement.executeUpdate();
        }
        return id;
    }

    private UUID newCalendar(Connection connection) throws SQLException {
        UUID id = UUID.randomUUID();
        insertCalendar(connection, id, "Calendar " + id, false);
        return id;
    }

    private static void setTimestamp(PreparedStatement statement, int index, OffsetDateTime value)
            throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.TIMESTAMP_WITH_TIMEZONE);
        } else {
            statement.setObject(index, value);
        }
    }

    private static void setLong(PreparedStatement statement, int index, Long value) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.BIGINT);
        } else {
            statement.setLong(index, value);
        }
    }

    private void insertCycle(Connection connection, UUID id, UUID ticketId, int number, String reopenReason)
            throws SQLException {
        String sql = "INSERT INTO ticket_resolution_cycles (id, ticket_id, cycle_number, opened_at, closed_at,"
                + " reopen_reason, created_at, created_by, updated_at, updated_by, version)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, id);
            setUuid(statement, 2, ticketId);
            statement.setInt(3, number);
            statement.setObject(4, now().minusDays(1));
            setTimestamp(statement, 5, null);
            statement.setString(6, reopenReason);
            statement.setObject(7, now());
            statement.setString(8, "test");
            statement.setObject(9, now());
            statement.setString(10, "test");
            statement.setLong(11, 0L);
            statement.executeUpdate();
        }
    }

    private void closeCycle(Connection connection, UUID cycleId) throws SQLException {
        try (PreparedStatement statement =
                connection.prepareStatement("UPDATE ticket_resolution_cycles SET closed_at = ? WHERE id = ?")) {
            statement.setObject(1, now());
            setUuid(statement, 2, cycleId);
            assertThat(statement.executeUpdate()).isEqualTo(1);
        }
    }

    private void insertResolution(Connection connection, UUID id, UUID cycleId, UUID ticketId, UUID supersedesId,
            long calendarSeconds, String outcome) throws SQLException {
        String sql = "INSERT INTO ticket_resolutions (id, cycle_id, ticket_id, supersedes_id, resolved_at,"
                + " resolved_by, summary, root_cause, calendar_seconds, sla_outcome, created_at, created_by)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, id);
            setUuid(statement, 2, cycleId);
            setUuid(statement, 3, ticketId);
            setUuid(statement, 4, supersedesId);
            statement.setObject(5, now());
            statement.setString(6, "test");
            statement.setString(7, "Reinstalled the VPN client.");
            statement.setString(8, "Corrupted client profile.");
            statement.setLong(9, calendarSeconds);
            statement.setString(10, outcome);
            statement.setObject(11, now());
            statement.setString(12, "test");
            statement.executeUpdate();
        }
    }

    private void insertSession(Connection connection, UUID investigationId, UUID userId, OffsetDateTime startedAt,
            OffsetDateTime stoppedAt, String endKind) throws SQLException {
        String sql = "INSERT INTO ticket_investigation_sessions (id, investigation_id, app_user_id, started_at,"
                + " stopped_at, end_kind, created_at, created_by, updated_at, updated_by)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, UUID.randomUUID());
            setUuid(statement, 2, investigationId);
            setUuid(statement, 3, userId);
            statement.setObject(4, startedAt);
            setTimestamp(statement, 5, stoppedAt);
            statement.setString(6, endKind);
            statement.setObject(7, now());
            statement.setString(8, "test");
            statement.setObject(9, now());
            statement.setString(10, "test");
            statement.executeUpdate();
        }
    }

    private void insertTimeEntry(Connection connection, UUID ticketId, String status, OffsetDateTime enteredAt,
            OffsetDateTime exitedAt, Long durationSeconds) throws SQLException {
        String sql = "INSERT INTO ticket_time_entries (id, ticket_id, status, entered_at, exited_at,"
                + " duration_seconds, created_at, created_by, updated_at, updated_by)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, UUID.randomUUID());
            setUuid(statement, 2, ticketId);
            statement.setString(3, status);
            statement.setObject(4, enteredAt);
            setTimestamp(statement, 5, exitedAt);
            setLong(statement, 6, durationSeconds);
            statement.setObject(7, now());
            statement.setString(8, "test");
            statement.setObject(9, now());
            statement.setString(10, "test");
            statement.executeUpdate();
        }
    }

    private void insertCalendar(Connection connection, UUID id, String name, boolean isDefault)
            throws SQLException {
        String sql = "INSERT INTO sla_calendars (id, name, zone_id, is_default, created_at, created_by,"
                + " updated_at, updated_by, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, id);
            statement.setString(2, name);
            statement.setString(3, "Europe/Lisbon");
            statement.setBoolean(4, isDefault);
            statement.setObject(5, now());
            statement.setString(6, "test");
            statement.setObject(7, now());
            statement.setString(8, "test");
            statement.setLong(9, 0L);
            statement.executeUpdate();
        }
    }

    private void insertWorkingHours(Connection connection, UUID calendarId, int day, int start, int end)
            throws SQLException {
        String sql = "INSERT INTO sla_calendar_working_hours (id, calendar_id, day_of_week, start_seconds,"
                + " end_seconds, created_at, created_by, updated_at, updated_by)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, UUID.randomUUID());
            setUuid(statement, 2, calendarId);
            statement.setInt(3, day);
            statement.setInt(4, start);
            statement.setInt(5, end);
            statement.setObject(6, now());
            statement.setString(7, "test");
            statement.setObject(8, now());
            statement.setString(9, "test");
            statement.executeUpdate();
        }
    }

    private void insertHoliday(Connection connection, UUID calendarId, LocalDate date) throws SQLException {
        String sql = "INSERT INTO sla_calendar_holidays (id, calendar_id, holiday_on, description,"
                + " is_recurring_yearly, created_at, created_by, updated_at, updated_by)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, UUID.randomUUID());
            setUuid(statement, 2, calendarId);
            statement.setObject(3, date);
            statement.setString(4, "Holiday");
            statement.setBoolean(5, true);
            statement.setObject(6, now());
            statement.setString(7, "test");
            statement.setObject(8, now());
            statement.setString(9, "test");
            statement.executeUpdate();
        }
    }

    private UUID insertPolicy(Connection connection, UUID priorityId, UUID calendarId, String timingMode,
            long resolutionSeconds, int warningPct, int criticalPct, String escalation, boolean active)
            throws SQLException {
        UUID id = UUID.randomUUID();
        String sql = "INSERT INTO sla_policies (id, priority_id, calendar_id, timing_mode, target_response_seconds,"
                + " target_resolution_seconds, waiting_pauses_clock, warning_pct, critical_pct,"
                + " escalation_thresholds, effective_from, is_active, created_at, created_by, updated_at,"
                + " updated_by, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, id);
            setUuid(statement, 2, priorityId);
            setUuid(statement, 3, calendarId);
            statement.setString(4, timingMode);
            setLong(statement, 5, null);
            statement.setLong(6, resolutionSeconds);
            statement.setBoolean(7, true);
            statement.setInt(8, warningPct);
            statement.setInt(9, criticalPct);
            statement.setString(10, escalation);
            statement.setObject(11, now());
            statement.setBoolean(12, active);
            statement.setObject(13, now());
            statement.setString(14, "test");
            statement.setObject(15, now());
            statement.setString(16, "test");
            statement.setLong(17, 0L);
            statement.executeUpdate();
        }
        return id;
    }

    private void insertTracking(Connection connection, UUID cycleId, UUID ticketId, UUID policyId, String state,
            long consumedSeconds, OffsetDateTime resolvedAt) throws SQLException {
        String sql = "INSERT INTO sla_tracking (id, cycle_id, ticket_id, policy_id, cycle_started_at, resolved_at,"
                + " consumed_seconds, waiting_seconds, sla_state, created_at, created_by, updated_at, updated_by,"
                + " version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, UUID.randomUUID());
            setUuid(statement, 2, cycleId);
            setUuid(statement, 3, ticketId);
            setUuid(statement, 4, policyId);
            statement.setObject(5, now().minusHours(1));
            setTimestamp(statement, 6, resolvedAt);
            statement.setLong(7, consumedSeconds);
            statement.setLong(8, 0L);
            statement.setString(9, state);
            statement.setObject(10, now());
            statement.setString(11, "test");
            statement.setObject(12, now());
            statement.setString(13, "test");
            statement.setLong(14, 0L);
            statement.executeUpdate();
        }
    }

    private static String newReference() {
        return "I" + UUID.randomUUID().toString().replace("-", "").substring(0, 20).toUpperCase();
    }

    private void insertTicket(Connection connection, UUID id, String reference, String status, String priority)
            throws SQLException {
        insertTicket(connection, id, reference, status, priority, null, null);
    }

    private void insertTicket(Connection connection, UUID id, String reference, String status, String priority,
            OffsetDateTime archivedAt, String statusBeforeArchive) throws SQLException {
        String sql = "INSERT INTO tickets (id, easyvista_reference, subject, description, priority_code, status,"
                + " received_at, archived_at, status_before_archive, created_at, created_by, updated_at,"
                + " updated_by, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, id);
            statement.setString(2, reference);
            statement.setString(3, "VPN does not connect");
            statement.setString(4, "User reports error 809 when connecting.");
            statement.setString(5, priority);
            statement.setString(6, status);
            statement.setObject(7, now());
            if (archivedAt == null) {
                statement.setNull(8, Types.TIMESTAMP_WITH_TIMEZONE);
            } else {
                statement.setObject(8, archivedAt);
            }
            statement.setString(9, statusBeforeArchive);
            statement.setObject(10, now());
            statement.setString(11, "test");
            statement.setObject(12, now());
            statement.setString(13, "test");
            statement.setLong(14, 0L);
            statement.executeUpdate();
        }
    }

    private void updateTicketReference(Connection connection, UUID ticketId, String column, UUID value)
            throws SQLException {
        // column comes from the test code only (fixed literals), never from input.
        try (PreparedStatement statement =
                connection.prepareStatement("UPDATE tickets SET " + column + " = ? WHERE id = ?")) {
            setUuid(statement, 1, value);
            setUuid(statement, 2, ticketId);
            assertThat(statement.executeUpdate()).isEqualTo(1);
        }
    }

    private void insertHistory(Connection connection, UUID ticketId, String previous, String next)
            throws SQLException {
        String sql = "INSERT INTO ticket_status_history (id, ticket_id, previous_status, new_status, changed_at,"
                + " changed_by, reason, change_note, created_at, created_by)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, UUID.randomUUID());
            setUuid(statement, 2, ticketId);
            statement.setString(3, previous);
            statement.setString(4, next);
            statement.setObject(5, now());
            statement.setString(6, "test");
            statement.setString(7, null);
            statement.setString(8, null);
            statement.setObject(9, now());
            statement.setString(10, "test");
            statement.executeUpdate();
        }
    }

    private void insertTicketTag(Connection connection, UUID ticketId, UUID tagId) throws SQLException {
        String sql = "INSERT INTO ticket_tags (ticket_id, tag_id, created_at, created_by) VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, ticketId);
            setUuid(statement, 2, tagId);
            statement.setObject(3, now());
            statement.setString(4, "test");
            statement.executeUpdate();
        }
    }

    private void insertComment(Connection connection, UUID ticketId, String body) throws SQLException {
        String sql = "INSERT INTO ticket_comments (id, ticket_id, body, created_at, created_by, updated_at,"
                + " updated_by, version) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, UUID.randomUUID());
            setUuid(statement, 2, ticketId);
            statement.setString(3, body);
            statement.setObject(4, now());
            statement.setString(5, "test");
            statement.setObject(6, now());
            statement.setString(7, "test");
            statement.setLong(8, 0L);
            statement.executeUpdate();
        }
    }

    private void insertAttachment(Connection connection, UUID ticketId, String storageKey, long size, String sha)
            throws SQLException {
        String sql = "INSERT INTO ticket_attachments (id, ticket_id, original_name, storage_key, content_type,"
                + " size_bytes, sha256_checksum, created_at, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, UUID.randomUUID());
            setUuid(statement, 2, ticketId);
            statement.setString(3, "vpn-client.log");
            statement.setString(4, storageKey);
            statement.setString(5, "text/plain");
            statement.setLong(6, size);
            statement.setString(7, sha);
            statement.setObject(8, now());
            statement.setString(9, "test");
            statement.executeUpdate();
        }
    }

    private void insertFavorite(Connection connection, UUID userId, UUID ticketId, UUID articleId)
            throws SQLException {
        String sql = "INSERT INTO favorites (id, app_user_id, ticket_id, knowledge_article_id, created_at,"
                + " created_by) VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            setUuid(statement, 1, UUID.randomUUID());
            setUuid(statement, 2, userId);
            setUuid(statement, 3, ticketId);
            setUuid(statement, 4, articleId);
            statement.setObject(5, now());
            statement.setString(6, "test");
            statement.executeUpdate();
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
