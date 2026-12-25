package com.itsupport.commandcenter.importexport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.identity.domain.TokenHashing;
import com.itsupport.commandcenter.support.MutableClock;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * TASK-045 through the API, the real filter chain and one vendor's database: preview, the question about
 * unknown statuses, confirmation, reopenings. All names and texts are invented.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(AbstractImportIT.TestClockConfig.class)
abstract class AbstractImportIT {

    static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");
    static final String IMPORTS = "/api/v1/imports";
    private static final List<String> TITLES = List.of("Nº do Incidente / Pedido", "Data de Criação", "Estado",
            "Requerente", "Assunto", "Categoria", "Prioridade", "Entidade", "Email do Requerente",
            "Técnico de Suporte", "Estado do atraso", "Número Release", "Informação Adicional");

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(NOW);
        }
    }

    @Autowired
    MockMvc mockMvc;
    @Autowired
    ObjectMapper objectMapper;
    @Autowired
    private AppUserRepository users;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    MutableClock clock;

    final List<UUID> userIds = new ArrayList<>();
    /** Start of every reference of the test. */
    String prefix;
    SignedIn owner;

    record SignedIn(UUID userId, String token) {
    }

    @BeforeEach
    void signIn() throws Exception {
        clock.set(NOW);
        prefix = "IMP-" + UUID.randomUUID().toString().substring(0, 8) + "-";
        owner = signIn(Role.OWNER);
    }

    // ---------------------------------------------------------------- the 13 columns, three formats

    @ParameterizedTest
    @ValueSource(strings = {"csv", "xlsx", "json"})
    void shouldPreviewThenStoreTheThirteenColumns(String type) throws Exception {
        List<List<String>> rows = List.of(
                List.of(prefix + "1", "03/12/2026 14:05", "Em Progresso", "Ana Exemplo", "Impressão não sai",
                        "Categoria inexistente", "3", "Unidade Fictícia", "ana@example.test", "Rui Teste", "4",
                        "R-7", "Piso 2"),
                List.of(prefix + "2", "01/07/2026 09:00", "Assignado", "", "VPN", "", "P1", "", "", "", "", "", ""),
                List.of(prefix + "3", "31/02/2026", "Assignado", "", "", "", "9", "", "", "", "", "", ""));

        JsonNode job = upload("lista." + type, file(type, rows));
        assertThat(counts(job)).isEqualTo("total 3 valid 2 error 1 new 2 reopened 0 changed 0 unchanged 0");
        assertThat(job.get("status").asText()).isEqualTo("PREVIEWED");
        assertThat(job.get("fileType").asText()).isEqualToIgnoringCase(type);

        // AC-1: the bad row is listed with its line and every reason.
        JsonNode bad = rows(job, "?status=INVALID").get(0);
        assertThat(bad.get("line").asInt()).isEqualTo("json".equals(type) ? 3 : 4);
        assertThat(bad.get("easyVistaReference").asText()).isEqualTo(prefix + "3");
        assertThat(bad.get("messages")).hasSize(3);
        // Nothing is registered by a preview.
        assertThat(rows(job, "?kind=NEW")).hasSize(2).allMatch(row -> row.get("ticketId").isNull());

        JsonNode done = confirm(job, "SKIP");
        assertThat(done.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(done.get("importedRows").asInt()).isEqualTo(2);
        assertThat(done.get("failedRows").asInt()).isZero();

        JsonNode imported = rows(job, "?status=IMPORTED");
        assertThat(imported.get(0).get("messages").get(0).asText()).contains("Categoria inexistente");
        JsonNode ticket = ticket(imported.get(0));
        assertThat(ticket.get("easyVistaReference").asText()).isEqualTo(prefix + "1");
        assertThat(ticket.get("receivedAt").asText()).isEqualTo("2026-12-03T14:05:00Z");
        assertThat(ticket.get("status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(ticket.get("requesterName").asText()).isEqualTo("Ana Exemplo");
        assertThat(ticket.get("subject").asText()).isEqualTo("Impressão não sai");
        assertThat(ticket.get("priorityCode").asText()).isEqualTo("P3");
        assertThat(ticket.get("source")).isEqualTo(objectMapper.valueToTree(Map.of(
                "requesterEmail", "ana@example.test", "entityName", "Unidade Fictícia",
                "supportTechnician", "Rui Teste", "delayState", "4", "releaseNumber", "R-7",
                "additionalInfo", "Piso 2")));
        JsonNode second = ticket(imported.get(1));
        assertThat(second.get("status").asText()).isEqualTo("NEW");
        // Lisbon is one hour ahead of UTC in July.
        assertThat(second.get("receivedAt").asText()).isEqualTo("2026-07-01T08:00:00Z");
    }

    // ---------------------------------------------------------------- statuses, reopening, duplicates

    @Test
    void shouldAskWhatAStatusMeansAndReopenOnlyAfterConfirmation() throws Exception {
        confirm(upload("a.csv", csv(row("1", "Em Progresso", "VPN"), row("2", "Assignado", "Rato"))), "SKIP");
        clock.advance(Duration.ofMinutes(5));

        // AC-5: an unknown status is asked, not guessed.
        JsonNode job = upload("b.csv", csv(row("1", "Resolvido", "VPN"), row("2", "Assignado", "Rato")));
        assertThat(job.get("unknownStatuses")).extracting(JsonNode::asText).containsExactly("Resolvido");
        assertThat(counts(job)).isEqualTo("total 2 valid 1 error 1 new 0 reopened 0 changed 0 unchanged 1");
        mapStatus(job, "Resolvido", "ARCHIVED").andExpect(status().isUnprocessableEntity());
        JsonNode mapped = read(mapStatus(job, "resolvido", "RESOLVED").andExpect(status().isOk()));
        assertThat(mapped.get("unknownStatuses")).isEmpty();
        assertThat(counts(mapped)).isEqualTo("total 2 valid 2 error 0 new 0 reopened 0 changed 1 unchanged 1");
        JsonNode changed = rows(job, "?kind=CHANGED").get(0);
        assertThat(changed.get("changedFields")).extracting(JsonNode::asText).containsExactly("status");
        JsonNode done = confirm(job, "UPDATE");
        assertThat(done.get("importedRows").asInt()).isEqualTo(1);
        assertThat(done.get("skippedRows").asInt()).isEqualTo(1);
        assertThat(ticket(changed).get("status").asText()).isEqualTo("RESOLVED");
        clock.advance(Duration.ofMinutes(5));

        // AC-3: without a status column nothing is a reopening.
        JsonNode noStatus = upload("c.csv", ("Nº do Pedido;Data de Criação;Assunto;Prioridade\n"
                + prefix + "1;01/12/2026;VPN;3\n").getBytes(StandardCharsets.UTF_8));
        assertThat(counts(noStatus)).isEqualTo("total 1 valid 1 error 0 new 0 reopened 0 changed 0 unchanged 1");

        JsonNode reopened = upload("d.csv", csv(row("1", "Reaberto", "VPN")));
        assertThat(counts(reopened)).isEqualTo("total 1 valid 1 error 0 new 0 reopened 1 changed 0 unchanged 0");
        assertThat(ticket(changed).get("status").asText()).isEqualTo("RESOLVED");
        confirm(reopened, "UPDATE");
        assertThat(ticket(changed).get("status").asText()).isEqualTo("REOPENED");
        JsonNode cycles = read(mockMvc.perform(authorized(get("/api/v1/tickets/" + changed.get("ticketId").asText()
                + "/resolution-cycles"), owner)).andExpect(status().isOk()));
        assertThat(cycles).hasSize(2);
        assertThat(cycles.get(1).get("reopenReason").asText()).contains("d.csv");
    }

    @Test
    void shouldLeaveOrUpdateExistingTicketsAsChosen() throws Exception {
        confirm(upload("a.csv", csv(row("1", "Assignado", "VPN"))), "SKIP");
        byte[] corrected = csv(row("1", "Assignado", "VPN no piso 2"), row("2", "Reaberto", "Rato"));

        // AC-2: SKIP leaves the ticket; the choice has no default.
        JsonNode job = upload("b.csv", corrected);
        assertThat(counts(job)).isEqualTo("total 2 valid 2 error 0 new 1 reopened 0 changed 1 unchanged 0");
        mockMvc.perform(json(post(IMPORTS + "/" + id(job) + "/confirm"), "{}")).andExpect(status().isBadRequest());
        mockMvc.perform(json(post(IMPORTS + "/" + id(job) + "/confirm"), "{\"duplicateStrategy\":\"GUESS\"}"))
                .andExpect(status().isBadRequest());
        JsonNode skipped = confirm(job, "SKIP");
        assertThat(skipped.get("importedRows").asInt()).isEqualTo(1);
        assertThat(skipped.get("skippedRows").asInt()).isEqualTo(1);
        JsonNode existing = rows(job, "?status=SKIPPED").get(0);
        assertThat(ticket(existing).get("subject").asText()).isEqualTo("VPN");
        // Reopened before it was known here: registered as new, and the row says so.
        JsonNode unknownBefore = rows(job, "?status=IMPORTED").get(0);
        assertThat(ticket(unknownBefore).get("status").asText()).isEqualTo("NEW");
        assertThat(unknownBefore.get("messages").get(0).asText()).contains("registered as NEW");

        // UPDATE applies it. Previews made earlier do not overwrite what changed since.
        JsonNode stale = upload("c.csv", csv(row("3", "Assignado", "Ecrã")));
        JsonNode update = upload("d.csv", csv(row("1", "Assignado", "VPN no piso 2"), row("3", "Assignado", "Monitor")));
        assertThat(confirm(update, "UPDATE").get("importedRows").asInt()).isEqualTo(2);
        assertThat(ticket(existing).get("subject").asText()).isEqualTo("VPN no piso 2");
        assertThat(confirm(stale, "UPDATE").get("skippedRows").asInt()).isEqualTo(1);
        assertThat(rows(stale, "").get(0).get("messages").get(0).asText()).contains("changed after the preview");

        // Confirmed once only.
        mockMvc.perform(json(post(IMPORTS + "/" + id(job) + "/confirm"), "{\"duplicateStrategy\":\"UPDATE\"}"))
                .andExpect(status().isConflict());
        mapStatus(job, "Resolvido", "RESOLVED").andExpect(status().isConflict());
    }

    // ---------------------------------------------------------------- export (TASK-046)

    /** Escaped formulas in the file, and nothing to change when the same file is imported again. */
    @ParameterizedTest
    @ValueSource(strings = {"csv", "xlsx"})
    void shouldExportAFileThatTheImportReadsBackUnchanged(String type) throws Exception {
        confirm(upload("a.json", file("json", List.of(
                List.of(prefix + "1", "03/07/2026 14:05:09", "Em Progresso", "+Ana Exemplo", "=1+1; \"não\"", "", "3",
                        "@Unidade", "ana@example.test", "-Rui", "4", "R-7", "-one\ntwo"),
                List.of(prefix + "2", "01/12/2026 09:00", "Assignado", "", "VPN", "", "1", "", "", "", "", "", "")))),
                "SKIP");

        MockHttpServletResponse response = export("?format=" + type + "&timeZone=Europe/Lisbon&q=" + prefix, owner)
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"tickets-2026-12-22." + type + "\""))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn().getResponse();
        if ("csv".equals(type)) {
            assertThat(new String(response.getContentAsByteArray(), StandardCharsets.UTF_8)).contains(
                    prefix + "1;03/07/2026 14:05:09;Em Progresso;'+Ana Exemplo;\"'=1+1; \"\"não\"\"\";;3;'@Unidade;"
                            + "ana@example.test;'-Rui;4;R-7;\"'-one\ntwo\"");
        }

        JsonNode again = upload("again." + type, response.getContentAsByteArray());
        assertThat(counts(again)).isEqualTo("total 2 valid 2 error 0 new 0 reopened 0 changed 0 unchanged 2");
    }

    ResultActions export(String query, SignedIn user) throws Exception {
        return mockMvc.perform(authorized(get("/api/v1/exports/tickets" + query), user));
    }

    // ---------------------------------------------------------------- helpers

    /** Reference suffix, status and subject; the other columns are the same for every row. */
    List<String> row(String number, String status, String subject) {
        return List.of(prefix + number, "01/12/2026", status, "", subject, "", "3", "", "", "", "", "", "");
    }

    @SafeVarargs
    final byte[] csv(List<String>... rows) throws IOException {
        return file("csv", List.of(rows));
    }

    byte[] file(String type, List<List<String>> rows) throws IOException {
        return switch (type) {
            case "csv" -> (String.join(";", TITLES) + "\r\n" + rows.stream().map(row -> String.join(";", row))
                    .collect(Collectors.joining("\r\n"))).getBytes(Charset.forName("windows-1252"));
            case "json" -> objectMapper.writeValueAsBytes(rows.stream().map(row -> {
                Map<String, String> item = new LinkedHashMap<>();
                for (int i = 0; i < TITLES.size(); i++) {
                    item.put(TITLES.get(i), row.get(i));
                }
                return item;
            }).toList());
            default -> workbook(rows);
        };
    }

    private static byte[] workbook(List<List<String>> rows) throws IOException {
        try (XSSFWorkbook book = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet sheet = book.createSheet("Lista");
            fill(sheet.createRow(0), TITLES);
            for (int i = 0; i < rows.size(); i++) {
                fill(sheet.createRow(i + 1), rows.get(i));
            }
            book.write(out);
            return out.toByteArray();
        }
    }

    private static void fill(XSSFRow row, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            row.createCell(i).setCellValue(cells.get(i));
        }
    }

    ResultActions tryUpload(String name, byte[] content, SignedIn user) throws Exception {
        MockHttpServletRequestBuilder request = multipart(IMPORTS + "/preview")
                .file(new MockMultipartFile("file", name, "application/octet-stream", content))
                .param("timeZone", "Europe/Lisbon");
        return mockMvc.perform(authorized(request, user));
    }

    JsonNode upload(String name, byte[] content) throws Exception {
        return read(tryUpload(name, content, owner).andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION)).andExpect(jsonPath("$.fileName").value(name)));
    }

    JsonNode confirm(JsonNode job, String strategy) throws Exception {
        return read(mockMvc.perform(json(post(IMPORTS + "/" + id(job) + "/confirm"),
                "{\"duplicateStrategy\":\"" + strategy + "\"}")).andExpect(status().isOk()));
    }

    private ResultActions mapStatus(JsonNode job, String fileStatus, String status) throws Exception {
        return mockMvc.perform(json(post(IMPORTS + "/" + id(job) + "/status-mappings"), objectMapper
                .writeValueAsString(Map.of("mappings", List.of(Map.of("fileStatus", fileStatus, "status", status))))));
    }

    JsonNode rows(JsonNode job, String filter) throws Exception {
        return read(mockMvc.perform(authorized(get(IMPORTS + "/" + id(job) + "/rows" + filter), owner))
                .andExpect(status().isOk())).get("content");
    }

    JsonNode ticket(JsonNode row) throws Exception {
        return read(mockMvc.perform(authorized(get("/api/v1/tickets/" + row.get("ticketId").asText()), owner))
                .andExpect(status().isOk()));
    }

    static String id(JsonNode job) {
        return job.get("id").asText();
    }

    static String counts(JsonNode job) {
        return "total " + job.get("totalRows") + " valid " + job.get("validRows") + " error " + job.get("errorRows")
                + " new " + job.get("newTickets") + " reopened " + job.get("reopenedTickets") + " changed "
                + job.get("changedTickets") + " unchanged " + job.get("unchangedTickets");
    }

    JsonNode read(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    static MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, SignedIn user) {
        return user == null ? request : request.header(HttpHeaders.AUTHORIZATION, "Bearer " + user.token());
    }

    MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return authorized(request, owner).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    SignedIn signIn(Role role) throws Exception {
        String username = role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8);
        String password = TokenHashing.newRawToken();
        AppUser user = users.save(AppUser.create(UUID.randomUUID(), username, passwordEncoder.encode(password),
                "Import " + role.name(), role, "UTC", false));
        userIds.add(user.getId());
        JsonNode login = read(mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk()));
        return new SignedIn(user.getId(), login.get("accessToken").asText());
    }
}
