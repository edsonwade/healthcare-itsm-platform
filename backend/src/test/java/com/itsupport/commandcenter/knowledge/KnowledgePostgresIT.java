package com.itsupport.commandcenter.knowledge;

import static org.assertj.core.api.Assertions.assertThat;

import com.itsupport.commandcenter.knowledge.application.command.ArticleCommands.ArticleFields;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Knowledge articles on PostgreSQL, the primary database. */
@ActiveProfiles("test")
class KnowledgePostgresIT extends AbstractKnowledgeIT {

    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
    }

    /** The container is shared with every other integration test of the run. */
    @AfterEach
    void cleanUp() {
        for (UUID id : articleIds) {
            jdbc.update("DELETE FROM knowledge_article_tags WHERE article_id = ?", id);
            jdbc.update("DELETE FROM knowledge_article_tickets WHERE article_id = ?", id);
            jdbc.update("DELETE FROM knowledge_articles WHERE id = ?", id);
        }
        for (UUID id : ticketIds) {
            jdbc.update("DELETE FROM ticket_resolutions WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_time_entries WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_investigations WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_resolution_cycles WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", id);
            jdbc.update("DELETE FROM tickets WHERE id = ?", id);
        }
        tagIds.forEach(id -> jdbc.update("DELETE FROM tags WHERE id = ?", id));
        categoryIds.forEach(id -> jdbc.update("DELETE FROM ticket_categories WHERE id = ?", id));
    }

    /** Field weights exist on PostgreSQL only: Oracle Text ranks by how often the word occurs. */
    @Test
    void shouldRankAMatchInTheTitleAboveOneInTheWorkaround() {
        String word = word();
        UUID title = create(fields("About " + word, "Nothing")).id();
        UUID workaround = create(new ArticleFields("Printer", null, null, null, null, null, null, null, word, null,
                null, null)).id();

        assertThat(found(word)).containsExactly(title, workaround);
    }
}
