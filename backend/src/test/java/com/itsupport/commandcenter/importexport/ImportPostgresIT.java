package com.itsupport.commandcenter.importexport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import com.itsupport.commandcenter.ticket.application.TicketCommandService;
import com.itsupport.commandcenter.ticket.application.command.ArchiveTicketCommand;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** The import on PostgreSQL, with the access rules, the limits, the audit entry and a large file. */
@ActiveProfiles("test")
class ImportPostgresIT extends AbstractImportIT {

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TicketCommandService tickets;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
    }

    @AfterEach
    void cleanUp() {
        SecurityContextHolder.clearContext();
        for (UUID user : userIds) {
            jdbc.update("DELETE FROM audit_logs WHERE actor_id = ?", user);
            jdbc.update("DELETE FROM import_job_rows WHERE import_job_id IN"
                    + " (SELECT id FROM import_jobs WHERE app_user_id = ?)", user);
            jdbc.update("DELETE FROM import_jobs WHERE app_user_id = ?", user);
        }
        for (String table : List.of("ticket_resolutions", "sla_tracking", "ticket_time_entries",
                "ticket_resolution_cycles", "ticket_status_history")) {
            jdbc.update("DELETE FROM " + table + " WHERE ticket_id IN"
                    + " (SELECT id FROM tickets WHERE easyvista_reference LIKE ?)", prefix + "%");
        }
        jdbc.update("DELETE FROM tickets WHERE easyvista_reference LIKE ?", prefix + "%");
        for (UUID user : userIds) {
            jdbc.update("UPDATE auth_refresh_tokens SET replaced_by_id = NULL WHERE app_user_id = ?", user);
            jdbc.update("DELETE FROM auth_refresh_tokens WHERE app_user_id = ?", user);
            jdbc.update("DELETE FROM auth_revoked_access_tokens WHERE app_user_id = ?", user);
            jdbc.update("DELETE FROM app_users WHERE id = ?", user);
        }
    }

    @Test
    void shouldBeForTheOwnerOnly() throws Exception {
        JsonNode job = upload("a.csv", csv(row("1", "Assignado", "VPN")));
        String path = IMPORTS + "/" + id(job);
        for (Role role : List.of(Role.ANALYST, Role.VIEWER)) {
            SignedIn other = signIn(role);
            tryUpload("a.csv", csv(row("1", "Assignado", "VPN")), other).andExpect(status().isForbidden());
            mockMvc.perform(authorized(get(path), other)).andExpect(status().isForbidden());
            mockMvc.perform(authorized(get(path + "/rows"), other)).andExpect(status().isForbidden());
            mockMvc.perform(authorized(post(path + "/confirm"), other).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"duplicateStrategy\":\"SKIP\"}")).andExpect(status().isForbidden());
            mockMvc.perform(authorized(post(path + "/status-mappings"), other).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"mappings\":[{\"fileStatus\":\"x\",\"status\":\"NEW\"}]}"))
                    .andExpect(status().isForbidden());
        }
        tryUpload("a.csv", new byte[] {1}, null).andExpect(status().isUnauthorized());
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized());
        assertThat(ticketCount()).isZero();
    }

    @Test
    void shouldRefuseFilesThatCannotBeUsed() throws Exception {
        tryUpload("a.pdf", new byte[] {1}, owner).andExpect(status().isUnprocessableEntity());
        tryUpload("a.xlsx", "not a workbook".getBytes(StandardCharsets.UTF_8), owner)
                .andExpect(status().isUnprocessableEntity());
        tryUpload("a.csv", new byte[0], owner).andExpect(status().isUnprocessableEntity());
        tryUpload("a.csv", "Assunto;Prioridade\nVPN;3".getBytes(StandardCharsets.UTF_8), owner)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Nº do Incidente")));
        // AC-4: one byte over 10 MB, and one row over 20 000.
        tryUpload("a.csv", new byte[10 * 1024 * 1024 + 1], owner).andExpect(status().isPayloadTooLarge());
        String rows = "Nº do Pedido;Data de Criação;Assunto;Prioridade\n" + "x;1/12/2026;y;3\n".repeat(20_001);
        tryUpload("a.csv", rows.getBytes(StandardCharsets.UTF_8), owner).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("more than 20000 rows")));
        MockMultipartFile file = new MockMultipartFile("file", "a.csv", null, csv(row("1", "Assignado", "VPN")));
        mockMvc.perform(authorized(multipart(IMPORTS + "/preview").file(file), owner))
                .andExpect(status().isBadRequest());
        mockMvc.perform(authorized(multipart(IMPORTS + "/preview").file(file).param("timeZone", "Mars/Base"), owner))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(authorized(get(IMPORTS + "/" + UUID.randomUUID()), owner)).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM import_jobs WHERE app_user_id = ?", Long.class,
                owner.userId())).isZero();
    }

    @Test
    void shouldReportRepeatedReferencesAndRefuseAnImportWithoutValidRows() throws Exception {
        // Some browsers send the whole path: only the name is kept.
        JsonNode repeated = read(tryUpload("C:\\lists\\a.csv", csv(row("1", "Assignado", "VPN"),
                row("1", "Assignado", "VPN")), owner).andExpect(status().isCreated()));
        assertThat(repeated.get("fileName").asText()).isEqualTo("a.csv");
        assertThat(counts(repeated)).isEqualTo("total 2 valid 1 error 1 new 1 reopened 0 changed 0 unchanged 0");
        assertThat(rows(repeated, "?status=INVALID").get(0).get("messages").get(0).asText())
                .isEqualTo("The reference is already on line 2.");

        JsonNode bad = upload("b.csv", csv(row("2", "Suspenso", "VPN")));
        mockMvc.perform(json(post(IMPORTS + "/" + id(bad) + "/confirm"), "{\"duplicateStrategy\":\"SKIP\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void shouldLeaveArchivedTicketsAlone() throws Exception {
        JsonNode first = upload("a.csv", csv(row("1", "Assignado", "VPN")));
        confirm(first, "SKIP");
        JsonNode stored = ticket(rows(first, "").get(0));
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("owner", null, "ROLE_OWNER"));
        tickets.archive(new ArchiveTicketCommand(UUID.fromString(stored.get("id").asText()),
                stored.get("version").asLong(), "done", null));
        SecurityContextHolder.clearContext();

        JsonNode job = upload("b.csv", csv(row("1", "Em Progresso", "Outro assunto")));
        assertThat(counts(job)).isEqualTo("total 1 valid 1 error 0 new 0 reopened 0 changed 0 unchanged 1");
        assertThat(rows(job, "").get(0).get("messages").get(0).asText()).contains("archived");
        confirm(job, "UPDATE");
        assertThat(ticket(rows(first, "").get(0)).get("subject").asText()).isEqualTo("VPN");
    }

    /** More rows than the owner's real list (954); three chunks, the last one of a single row. */
    @Test
    @SuppressWarnings("unchecked")
    void shouldImportALargeFileInChunksAndAuditItOnce() throws Exception {
        List<String>[] rows = IntStream.range(0, 1_001)
                .mapToObj(i -> row(String.valueOf(i), i % 2 == 0 ? "Assignado" : "Em Progresso", "Assunto " + i))
                .toArray(List[]::new);
        JsonNode done = confirm(upload("lista.csv", csv(rows)), "SKIP");

        assertThat(done.get("importedRows").asInt()).isEqualTo(1_001);
        assertThat(ticketCount()).isEqualTo(1_001);
        List<Map<String, Object>> audit = jdbc.queryForList("SELECT * FROM audit_logs WHERE actor_id = ?"
                + " AND action = 'TICKETS_IMPORTED'", owner.userId());
        assertThat(audit).hasSize(1);
        assertThat(audit.get(0).get("entity_id")).hasToString(id(done));
        assertThat(audit.get(0).get("outcome")).isEqualTo("SUCCESS");
        assertThat(audit.get(0).get("summary"))
                .isEqualTo("CSV import: 1001 new, 0 reopened, 0 changed, 0 skipped, 0 failed.");
    }

    // ---------------------------------------------------------------- export (TASK-046)

    @Test
    void shouldExportWhatTheFiltersAskForAndAuditEachExport() throws Exception {
        confirm(upload("a.csv", csv(row("1", "Assignado", "VPN"), row("2", "Em Progresso", "Rato"))), "SKIP");
        String all = exported("&q=" + prefix);
        assertThat(all).contains(prefix + "1;", prefix + "2;");
        assertThat(exported("&status=IN_PROGRESS&priority=P3&q=" + prefix)).contains(prefix + "2;")
                .doesNotContain(prefix + "1;");
        assertThat(exported("&priority=P1&q=" + prefix)).doesNotContain(prefix);

        List<String> audit = jdbc.queryForList("SELECT summary FROM audit_logs WHERE actor_id = ?"
                + " AND action = 'TICKETS_EXPORTED' AND outcome = 'SUCCESS'", String.class, owner.userId());
        assertThat(audit).containsExactlyInAnyOrder("CSV export: 2 tickets, filtered.",
                "CSV export: 1 tickets, filtered.", "CSV export: 0 tickets, filtered.");
    }

    @Test
    void shouldExportForTheOwnerOnlyAndRefuseInvalidRequests() throws Exception {
        String valid = "?format=csv&timeZone=UTC";
        for (Role role : List.of(Role.ANALYST, Role.VIEWER)) {
            export(valid, signIn(role)).andExpect(status().isForbidden());
        }
        export(valid, null).andExpect(status().isUnauthorized());
        export("?format=pdf&timeZone=UTC", owner).andExpect(status().isBadRequest());
        export("?format=csv", owner).andExpect(status().isBadRequest());
        export(valid + "&status=GONE", owner).andExpect(status().isBadRequest());
        export(valid + "&priority=P9", owner).andExpect(status().isBadRequest());
        export("?format=csv&timeZone=Mars/Base", owner).andExpect(status().isUnprocessableEntity());
        for (UUID user : userIds) {
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs WHERE actor_id = ?"
                    + " AND action = 'TICKETS_EXPORTED'", Long.class, user)).isZero();
        }
    }

    private String exported(String filters) throws Exception {
        return export("?format=csv&timeZone=UTC" + filters, owner).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private long ticketCount() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM tickets WHERE easyvista_reference LIKE ?", Long.class,
                prefix + "%");
        return count == null ? 0 : count;
    }
}
