package com.itsupport.commandcenter.ticket.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.identity.domain.TokenHashing;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/**
 * TASK-022: secure ticket attachments on the full application, the real filter chain and a
 * PostgreSQL Testcontainer. The context gets its own empty attachment root and a 64 KB limit, so
 * the files each test leaves (or must not leave) can be counted. That context is used by no other
 * class, so it is closed afterwards: kept in the test context cache, its connection pool would
 * count against the shared PostgreSQL container's connection limit.
 */
@DirtiesContext
@SpringBootTest(properties = "app.attachments.max-size=64KB")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TicketAttachmentApiIT {

    private static final String TICKETS = "/api/v1/tickets";
    private static final int LIMIT = 64 * 1024;
    private static final Path ROOT = newRoot();

    static final byte[] PDF = "%PDF-1.7\n1 0 obj << >> endobj\n%%EOF\n".getBytes(StandardCharsets.ISO_8859_1);
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D, 'I', 'H', 'D', 'R'};
    static final byte[] EXE = {'M', 'Z', (byte) 0x90, 0, 3, 0, 0, 0, 4, 0};

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
        registry.add("app.attachments.root", ROOT::toString);
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private AppUserRepository users;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JdbcTemplate jdbc;

    /** Rows created by the current test, as (table, id), removed in reverse order afterwards. */
    private final List<String[]> created = new ArrayList<>();

    private String suffix;
    private String analyst;
    private String ticketId;

    @BeforeEach
    void signInAndRegister() throws Exception {
        suffix = UUID.randomUUID().toString().substring(0, 8);
        analyst = token(Role.ANALYST);
        ticketId = register("ATT-" + suffix);
    }

    @AfterEach
    void removeRows() {
        for (int i = created.size() - 1; i >= 0; i--) {
            String[] row = created.get(i);
            UUID id = UUID.fromString(row[1]);
            switch (row[0]) {
                case "app_users" -> {
                    jdbc.update("UPDATE auth_refresh_tokens SET replaced_by_id = NULL WHERE app_user_id = ?", id);
                    jdbc.update("DELETE FROM auth_refresh_tokens WHERE app_user_id = ?", id);
                    jdbc.update("DELETE FROM auth_revoked_access_tokens WHERE app_user_id = ?", id);
                }
                case "tickets" -> {
                    jdbc.update("DELETE FROM ticket_attachments WHERE ticket_id = ?", id);
                    jdbc.update("DELETE FROM ticket_time_entries WHERE ticket_id = ?", id);
                    jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", id);
                    jdbc.update("DELETE FROM ticket_resolutions WHERE ticket_id = ?", id);
                    jdbc.update("DELETE FROM ticket_resolution_cycles WHERE ticket_id = ?", id);
                    jdbc.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", id);
                }
                default -> { }
            }
            jdbc.update("DELETE FROM " + row[0] + " WHERE id = ?", id);
        }
        created.clear();
    }

    // ---------------------------------------------------------------- upload, list, download

    @Test
    void shouldStoreUnderAGeneratedNameWithChecksumAndDownloadAsAnAttachment() throws Exception {
        long filesBefore = storedFiles();

        ResultActions upload = mockMvc.perform(upload(ticketId, file("Relatório VPN.pdf", PDF), analyst))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticketId").value(ticketId))
                .andExpect(jsonPath("$.fileName").value("Relatório VPN.pdf"))
                .andExpect(jsonPath("$.contentType").value("application/pdf"))
                .andExpect(jsonPath("$.sizeBytes").value(PDF.length))
                .andExpect(jsonPath("$.sha256Checksum").value(sha256(PDF)))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.storageKey").doesNotExist());
        String id = read(upload).get("id").asText();
        String location = TICKETS + "/" + ticketId + "/attachments/" + id;
        upload.andExpect(header().string(HttpHeaders.LOCATION, endsWith(location)));

        // Stored once, under {yyyy}/{mm}/{id}: the user's name never reaches the filesystem.
        assertThat(storedFiles()).isEqualTo(filesBefore + 1);
        String key = jdbc.queryForObject("SELECT storage_key FROM ticket_attachments WHERE id = ?", String.class,
                UUID.fromString(id));
        assertThat(key).matches("\\d{4}/\\d{2}/" + id);
        assertThat(Files.readAllBytes(ROOT.resolve(key))).isEqualTo(PDF);
        try (Stream<Path> walk = Files.walk(ROOT)) {
            assertThat(walk.map(Path::toString)).noneMatch(path -> path.contains("Relat"));
        }

        mockMvc.perform(authorized(get(TICKETS + "/" + ticketId + "/attachments"), analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(id));
        mockMvc.perform(authorized(get(location), analyst))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sha256Checksum").value(sha256(PDF)));

        mockMvc.perform(authorized(get(location + "/content"), analyst))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
                .andExpect(header().longValue(HttpHeaders.CONTENT_LENGTH, PDF.length))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, startsWith("attachment;")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        containsString("filename*=UTF-8''Relat%C3%B3rio%20VPN.pdf")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; sandbox"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")));
    }

    @Test
    void shouldAcceptEachAllowedTypeWhenTheContentMatches() throws Exception {
        mockMvc.perform(upload(ticketId, file("screen.PNG", PNG), analyst)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentType").value("image/png"));
        mockMvc.perform(upload(ticketId, file("app.log", "2026-12-19 ERROR ligação recusada\r\n"
                .getBytes(StandardCharsets.UTF_8)), analyst)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentType").value("text/plain"));
        mockMvc.perform(upload(ticketId, file("export.csv", "id;subject\n1;VPN\n".getBytes(StandardCharsets.UTF_8)),
                analyst)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentType").value("text/csv"));
        mockMvc.perform(upload(ticketId, file("notes.docx",
                zip("[Content_Types].xml", "_rels/.rels", "word/document.xml")), analyst))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.contentType")
                        .value("application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
        mockMvc.perform(upload(ticketId, file("sheet.xlsx", zip("[Content_Types].xml", "xl/workbook.xml")),
                analyst)).andExpect(status().isCreated());

        mockMvc.perform(authorized(get(TICKETS + "/" + ticketId + "/attachments"), analyst))
                .andExpect(jsonPath("$", hasSize(5)));
    }

    // ---------------------------------------------------------------- AC-1: hostile names

    @ParameterizedTest
    @ValueSource(strings = {
        "../../etc/passwd.pdf", "..\\..\\Windows\\win.ini.pdf", "/etc/cron.d/x.pdf", "C:\\temp\\x.pdf",
        "C:x.pdf", "a/b.pdf", "report..pdf", "evil\u202Efdp.pdf", "nul\u0000.pdf", "no-extension"
    })
    void shouldRefuseTraversalAndHostileNamesAndStoreNothing(String hostile) throws Exception {
        long filesBefore = storedFiles();

        mockMvc.perform(upload(ticketId, file(hostile, PDF), analyst))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.type").value("urn:itsupport:problem:business-rule-violation"))
                .andExpect(jsonPath("$.detail").value(startsWith("The file name")));

        assertThat(attachmentRows()).isZero();
        assertThat(storedFiles()).isEqualTo(filesBefore);
    }

    // ---------------------------------------------------------------- AC-4: allow-list and magic bytes

    @Test
    void shouldRefuseTypesOffTheListAndContentThatDoesNotMatchItsExtension() throws Exception {
        long filesBefore = storedFiles();

        mockMvc.perform(upload(ticketId, file("setup.exe", EXE), analyst))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(startsWith("Files of type .exe are not accepted. Accepted: ")));
        mockMvc.perform(upload(ticketId, file("page.html", "<script>alert(1)</script>".getBytes()), analyst))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(upload(ticketId, file("logo.svg", "<svg onload=alert(1)/>".getBytes()), analyst))
                .andExpect(status().isUnprocessableEntity());
        // zip is off by default.
        mockMvc.perform(upload(ticketId, file("bundle.zip", zip("a.txt")), analyst))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(startsWith("Files of type .zip are not accepted.")));

        // Renamed files: the first bytes decide, not the name or the declared content type.
        mockMvc.perform(upload(ticketId, new MockMultipartFile("file", "invoice.pdf", "application/pdf", EXE),
                analyst))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("The file's content is not that of a .pdf file."));
        mockMvc.perform(upload(ticketId, file("photo.jpg", PNG), analyst))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(upload(ticketId, file("readme.txt", EXE), analyst))
                .andExpect(status().isUnprocessableEntity());
        // A plain zip (or a .docm) renamed to an Office extension.
        mockMvc.perform(upload(ticketId, file("notes.docx", zip("payload.exe")), analyst))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("The file's content is not that of a .docx file."));
        mockMvc.perform(upload(ticketId, file("macro.docx",
                zip("[Content_Types].xml", "word/document.xml", "word/vbaProject.bin")), analyst))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("Documents with macros are not accepted."));
        mockMvc.perform(upload(ticketId, file("empty.pdf", new byte[0]), analyst))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value("The file is empty."));

        // Files stored before a refusal are removed when the upload rolls back.
        assertThat(attachmentRows()).isZero();
        assertThat(storedFiles()).isEqualTo(filesBefore);
    }

    @Test
    void shouldNeedTheFilePart() throws Exception {
        mockMvc.perform(authorized(multipart(TICKETS + "/" + ticketId + "/attachments")
                .file(new MockMultipartFile("other", "x.pdf", "application/pdf", PDF)), analyst))
                .andExpect(status().isBadRequest());
        mockMvc.perform(authorized(post(TICKETS + "/" + ticketId + "/attachments"), analyst)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnsupportedMediaType());
        assertThat(attachmentRows()).isZero();
    }

    // ---------------------------------------------------------------- AC-2: oversize -> 413

    @Test
    void shouldRefuseFilesAboveTheLimitWith413AndAcceptExactlyTheLimit() throws Exception {
        long filesBefore = storedFiles();
        byte[] tooLarge = text(LIMIT + 1);

        mockMvc.perform(upload(ticketId, file("big.log", tooLarge), analyst))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.type").value("urn:itsupport:problem:payload-too-large"))
                .andExpect(jsonPath("$.title").value("Payload too large"))
                .andExpect(jsonPath("$.traceId").isNotEmpty());
        assertThat(attachmentRows()).isZero();
        assertThat(storedFiles()).isEqualTo(filesBefore);

        mockMvc.perform(upload(ticketId, file("limit.log", text(LIMIT)), analyst))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sizeBytes").value(LIMIT));
    }

    // ---------------------------------------------------------------- AC-5: security matrix and rules

    @Test
    void shouldRequireASignInAndKeepViewersReadOnly() throws Exception {
        String id = read(mockMvc.perform(upload(ticketId, file("a.pdf", PDF), analyst))
                .andExpect(status().isCreated())).get("id").asText();
        String list = TICKETS + "/" + ticketId + "/attachments";

        mockMvc.perform(get(list)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(list + "/" + id)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(list + "/" + id + "/content")).andExpect(status().isUnauthorized());
        mockMvc.perform(multipart(list).file(file("b.pdf", PDF))).andExpect(status().isUnauthorized());

        String viewer = token(Role.VIEWER);
        mockMvc.perform(authorized(get(list), viewer)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(authorized(get(list + "/" + id + "/content"), viewer))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF));
        mockMvc.perform(upload(ticketId, file("b.pdf", PDF), viewer)).andExpect(status().isForbidden());

        String owner = token(Role.OWNER);
        mockMvc.perform(upload(ticketId, file("c.pdf", PDF), owner)).andExpect(status().isCreated());
        assertThat(attachmentRows()).isEqualTo(2);
    }

    @Test
    void shouldRefuseUploadsToArchivedOrUnknownTicketsAndHideOtherTicketsAttachments() throws Exception {
        String id = read(mockMvc.perform(upload(ticketId, file("a.pdf", PDF), analyst))
                .andExpect(status().isCreated())).get("id").asText();
        String otherTicket = register("ATT2-" + suffix);

        // An attachment is only reachable under its own ticket.
        mockMvc.perform(authorized(get(TICKETS + "/" + otherTicket + "/attachments/" + id + "/content"), analyst))
                .andExpect(status().isNotFound());
        mockMvc.perform(authorized(get(TICKETS + "/" + ticketId + "/attachments/" + UUID.randomUUID()), analyst))
                .andExpect(status().isNotFound());
        mockMvc.perform(authorized(get(TICKETS + "/" + UUID.randomUUID() + "/attachments"), analyst))
                .andExpect(status().isNotFound());
        mockMvc.perform(upload(UUID.randomUUID().toString(), file("a.pdf", PDF), analyst))
                .andExpect(status().isNotFound());

        mockMvc.perform(authorized(post(TICKETS + "/" + otherTicket + "/archive"), analyst)
                .contentType(MediaType.APPLICATION_JSON).content(json(Map.of("version", 0))))
                .andExpect(status().isOk());
        mockMvc.perform(upload(otherTicket, file("late.pdf", PDF), analyst))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("The ticket is archived. Unarchive it before changing it."));
        assertThat(count("SELECT COUNT(*) FROM ticket_attachments WHERE ticket_id = ?", otherTicket)).isZero();
    }

    // ---------------------------------------------------------------- helpers

    private MockHttpServletRequestBuilder upload(String ticket, MockMultipartFile file, String token) {
        MockMultipartHttpServletRequestBuilder request = multipart(TICKETS + "/" + ticket + "/attachments");
        return authorized(request.file(file), token);
    }

    private static MockMultipartFile file(String name, byte[] content) {
        return new MockMultipartFile("file", name, MediaType.APPLICATION_OCTET_STREAM_VALUE, content);
    }

    private static byte[] zip(String... entries) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (String entry : entries) {
                out.putNextEntry(new ZipEntry(entry));
                out.write("<x/>".getBytes(StandardCharsets.UTF_8));
                out.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private static byte[] text(int length) {
        byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++) {
            bytes[i] = (byte) (i % 80 == 79 ? '\n' : 'a' + i % 26);
        }
        return bytes;
    }

    private long attachmentRows() {
        return count("SELECT COUNT(*) FROM ticket_attachments WHERE ticket_id = ?", ticketId);
    }

    private static long storedFiles() throws IOException {
        try (Stream<Path> walk = Files.walk(ROOT)) {
            return walk.filter(Files::isRegularFile).count();
        }
    }

    private static Path newRoot() {
        try {
            return Files.createTempDirectory("pitscc-attachment-it");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private String register(String reference) throws Exception {
        String body = json(Map.of("easyVistaReference", reference, "subject", "Subject " + reference,
                "priorityCode", "P3", "receivedAt", "2026-12-18T08:30:00Z"));
        JsonNode node = read(mockMvc.perform(authorized(post(TICKETS), analyst)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated()));
        return track("tickets", node.get("id").asText());
    }

    private long count(String sql, Object arg) {
        return jdbc.queryForObject(sql, Long.class, arg instanceof String text ? UUID.fromString(text) : arg);
    }

    private String track(String table, String id) {
        created.add(new String[] {table, id});
        return id;
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode read(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private static String sha256(byte[] content) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private String token(Role role) throws Exception {
        String username = role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8);
        String password = TokenHashing.newRawToken();
        AppUser user = users.save(AppUser.create(UUID.randomUUID(), username, passwordEncoder.encode(password),
                "Attachment " + role.name(), role, "UTC", false));
        track("app_users", user.getId().toString());
        String body = json(Map.of("username", username, "password", password));
        ResultActions login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(body)).andExpect(status().isOk());
        return read(login).get("accessToken").asText();
    }
}
