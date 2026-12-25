package com.itsupport.commandcenter.analytics;

import com.itsupport.commandcenter.support.PostgresTestDatabase;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Performance figures and score on PostgreSQL, the primary database. */
@ActiveProfiles("test")
class PerformancePostgresIT extends AbstractPerformanceIT {

    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
    }

    /** The container is shared with every other integration test of the run. */
    @AfterEach
    void cleanUp() {
        for (UUID id : ticketIds) {
            jdbc.update("DELETE FROM ticket_resolutions WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_time_entries WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_resolution_cycles WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM tickets WHERE id = ?", id);
        }
        policyIds.forEach(id -> jdbc.update("DELETE FROM sla_policies WHERE id = ?", id));
        configIds.forEach(id -> jdbc.update("DELETE FROM performance_score_config WHERE id = ?", id));
        jdbc.update("DELETE FROM ticket_categories WHERE id = ?", categoryId);
        jdbc.update("DELETE FROM analysts WHERE id = ?", analystId);
        jdbc.update("DELETE FROM app_users WHERE id = ?", userId);
    }
}
