package com.itsupport.commandcenter.realtime.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itsupport.commandcenter.identity.application.AccessTokenIssuer;
import com.itsupport.commandcenter.identity.application.AccessTokenIssuer.AccessTokenClaims;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.identity.domain.TokenHashing;
import com.itsupport.commandcenter.realtime.application.ServerEventHub;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import com.itsupport.commandcenter.ticket.application.TicketUpdated;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * TASK-024: {@code /api/v1/stream} on the full application with a real HTTP server (the browser
 * opens it with {@code fetch} streaming, so the tests read it the same way), the real filter chain
 * and a PostgreSQL Testcontainer. The heartbeat runs every second here so it can be observed.
 *
 * <p>No test sleeps: they wait on the stream itself, each wait bounded by a timeout.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.realtime.heartbeat=PT1S")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StreamApiIT {

    private static final String STREAM = "/api/v1/stream";
    private static final Duration WAIT = Duration.ofSeconds(10);

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
    }

    @LocalServerPort
    private int port;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private AppUserRepository users;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private AccessTokenIssuer tokens;
    @Autowired
    private ApplicationEventPublisher events;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ServerEventHub hub;
    @Autowired
    private Clock clock;

    private final HttpClient http = HttpClient.newHttpClient();
    private final List<UUID> createdUsers = new ArrayList<>();
    private final List<UUID> createdTickets = new ArrayList<>();
    private final List<SseStream> openStreams = new ArrayList<>();

    private String suffix;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8);
    }

    @AfterEach
    void cleanUp() {
        openStreams.forEach(SseStream::close);
        for (UUID ticket : createdTickets) {
            jdbc.update("DELETE FROM favorites WHERE ticket_id = ?", ticket);
            jdbc.update("DELETE FROM ticket_comments WHERE ticket_id = ?", ticket);
            jdbc.update("DELETE FROM ticket_tags WHERE ticket_id = ?", ticket);
            jdbc.update("DELETE FROM ticket_time_entries WHERE ticket_id = ?", ticket);
            jdbc.update("DELETE FROM sla_tracking WHERE ticket_id = ?", ticket);
            jdbc.update("DELETE FROM ticket_resolutions WHERE ticket_id = ?", ticket);
            jdbc.update("DELETE FROM ticket_resolution_cycles WHERE ticket_id = ?", ticket);
            jdbc.update("DELETE FROM ticket_status_history WHERE ticket_id = ?", ticket);
            jdbc.update("DELETE FROM tickets WHERE id = ?", ticket);
        }
        for (UUID user : createdUsers) {
            jdbc.update("DELETE FROM favorites WHERE app_user_id = ?", user);
            jdbc.update("UPDATE auth_refresh_tokens SET replaced_by_id = NULL WHERE app_user_id = ?", user);
            jdbc.update("DELETE FROM auth_refresh_tokens WHERE app_user_id = ?", user);
            jdbc.update("DELETE FROM auth_revoked_access_tokens WHERE app_user_id = ?", user);
            jdbc.update("DELETE FROM app_users WHERE id = ?", user);
        }
    }

    // ---------------------------------------------------------------- AC-1 / AC-2: who may open it

    @Test
    void shouldRejectAStreamWithoutAToken() throws Exception {
        mockMvc.perform(get(STREAM).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
    }

    @Test
    void shouldRejectAStreamWithAnExpiredToken() throws Exception {
        AppUser user = user(Role.ANALYST);
        Instant now = clock.instant();
        String expired = issue(user, false, now.minus(Duration.ofMinutes(20)), now.minus(Duration.ofMinutes(10)));

        mockMvc.perform(get(STREAM).accept(MediaType.TEXT_EVENT_STREAM)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer error=\"invalid_token\""));
    }

    @Test
    void shouldRejectAStreamWithATamperedToken() throws Exception {
        String valid = login(Role.ANALYST);
        String tampered = valid.substring(0, valid.length() - 4) + (valid.endsWith("AAAA") ? "BBBB" : "AAAA");

        mockMvc.perform(get(STREAM).accept(MediaType.TEXT_EVENT_STREAM)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldNotAcceptTheTokenInTheQueryString() throws Exception {
        String valid = login(Role.ANALYST);

        mockMvc.perform(get(STREAM).accept(MediaType.TEXT_EVENT_STREAM).param("access_token", valid))
                .andExpect(status().isUnauthorized());

        // Over real HTTP as well: the browser could only ever do this through the URL.
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(
                        uri(STREAM + "?access_token=" + valid)).header(HttpHeaders.ACCEPT, "text/event-stream").GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(hub.openStreams()).isZero();
    }

    @Test
    void shouldRejectAStreamWhileThePasswordChangeIsPending() throws Exception {
        AppUser user = user(Role.ANALYST);
        Instant now = clock.instant();
        String pending = issue(user, true, now, now.plus(Duration.ofMinutes(5)));

        mockMvc.perform(get(STREAM).accept(MediaType.TEXT_EVENT_STREAM)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + pending))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- AC-5: stream and heartbeat

    @Test
    void shouldOpenTheStreamForAReadOnlyViewerAndSendHeartbeats() throws Exception {
        SseStream stream = open(login(Role.VIEWER));

        assertThat(stream.status()).isEqualTo(200);
        assertThat(stream.contentType()).startsWith(MediaType.TEXT_EVENT_STREAM_VALUE);
        assertThat(stream.awaitLine(":connected"::equals)).isPresent();
        assertThat(stream.awaitLine(":heartbeat"::equals)).isPresent();
    }

    // ---------------------------------------------------------------- AC-4: events after commit only

    @Test
    void shouldStreamTheRegistrationOfATicketAfterItCommitted() throws Exception {
        SseStream stream = open(login(Role.VIEWER));
        stream.awaitLine(":connected"::equals);
        String analyst = login(Role.ANALYST);

        String body = objectMapper.writeValueAsString(Map.of("easyVistaReference", "EV-RT-" + suffix,
                "subject", "Stream " + suffix, "priorityCode", "P2", "receivedAt", "2026-12-20T08:30:00Z"));
        ResultActions created = mockMvc.perform(post("/api/v1/tickets").contentType(MediaType.APPLICATION_JSON)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + analyst).content(body))
                .andExpect(status().isCreated());
        UUID ticketId = UUID.fromString(read(created).get("id").asText());
        createdTickets.add(ticketId);

        Frame frame = stream.awaitFrame(f -> "ticket.created".equals(f.event())
                        && ticketId.toString().equals(f.data().path("ticketId").asText()))
                .orElseThrow(() -> new AssertionError("no event for the registered ticket"));
        assertThat(frame.event()).isEqualTo("ticket.created");
        assertThat(frame.id()).isEqualTo(frame.data().get("id").asText());
        assertThat(frame.data().get("type").asText()).isEqualTo("ticket.created");
        assertThat(frame.data().at("/payload/easyVistaReference").asText()).isEqualTo("EV-RT-" + suffix);
        assertThat(frame.data().at("/payload/priorityCode").asText()).isEqualTo("P2");
        assertThat(frame.data().get("occurredAt").asText()).isNotBlank();
    }

    @Test
    void shouldNotStreamEventsOfRolledBackOrNonTransactionalPublications() throws Exception {
        SseStream stream = open(login(Role.ANALYST));
        stream.awaitLine(":connected"::equals);
        UUID rolledBack = UUID.randomUUID();
        UUID withoutTransaction = UUID.randomUUID();
        UUID committed = UUID.randomUUID();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        transaction.executeWithoutResult(status -> {
            events.publishEvent(new TicketUpdated(rolledBack, clock.instant()));
            status.setRollbackOnly();
        });
        events.publishEvent(new TicketUpdated(withoutTransaction, clock.instant()));
        transaction.executeWithoutResult(status -> events.publishEvent(new TicketUpdated(committed, clock.instant())));

        // Broadcasts run in order on this thread, so anything sent for the first two would arrive first.
        Frame frame = stream.awaitFrame(f -> committed.toString().equals(f.data().path("ticketId").asText()))
                .orElseThrow(() -> new AssertionError("no event for the committed change"));
        assertThat(frame.event()).isEqualTo("ticket.updated");
        assertThat(stream.seenFrames()).extracting(f -> f.data().path("ticketId").asText())
                .doesNotContain(rolledBack.toString(), withoutTransaction.toString());
    }

    // ---------------------------------------------------------------- AC-3: closed at token expiry

    @Test
    void shouldCloseTheStreamWhenTheAccessTokenExpires() throws Exception {
        AppUser user = user(Role.ANALYST);
        Instant now = clock.instant();
        // JWT 'exp' is a NumericDate in whole seconds: a sub-second expiry would be cut to the second
        // before, and the stream would rightly close up to 999 ms "early". Use the instant the token carries.
        Instant expiresAt = now.plus(Duration.ofSeconds(3)).truncatedTo(ChronoUnit.SECONDS);
        SseStream stream = open(issue(user, false, now, expiresAt));
        assertThat(stream.status()).isEqualTo(200);
        assertThat(stream.awaitLine(":connected"::equals)).isPresent();

        boolean ended = stream.awaitEnd(WAIT);

        assertThat(ended).as("stream ended by the server").isTrue();
        // Ended at expiry, not before (100 ms margin for clock granularity).
        assertThat(clock.instant()).isAfterOrEqualTo(expiresAt.minusMillis(100));
        assertThat(clock.instant()).isBefore(expiresAt.plus(WAIT));
    }

    // ---------------------------------------------------------------- helpers

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private SseStream open(String token) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri(STREAM))
                .header(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .GET().build();
        HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
        SseStream stream = new SseStream(response, objectMapper);
        openStreams.add(stream);
        return stream;
    }

    private AppUser user(Role role) {
        String username = "rt-" + role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8);
        AppUser user = users.save(AppUser.create(UUID.randomUUID(), username,
                passwordEncoder.encode(TokenHashing.newRawToken()), "Stream " + role.name(), role, "UTC", false));
        createdUsers.add(user.getId());
        return user;
    }

    private String issue(AppUser user, boolean passwordChangeRequired, Instant issuedAt, Instant expiresAt) {
        return tokens.issue(new AccessTokenClaims(UUID.randomUUID().toString(), user.getId(), user.getRole().name(),
                user.getTokenVersion(), passwordChangeRequired, issuedAt, expiresAt));
    }

    private String login(Role role) throws Exception {
        String username = "rt-" + role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 8);
        String password = TokenHashing.newRawToken();
        AppUser user = users.save(AppUser.create(UUID.randomUUID(), username, passwordEncoder.encode(password),
                "Stream " + role.name(), role, "UTC", false));
        createdUsers.add(user.getId());
        ResultActions login = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk());
        return read(login).get("accessToken").asText();
    }

    private JsonNode read(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }

    /** One parsed SSE message. */
    record Frame(String id, String event, JsonNode data) {
    }

    /**
     * Reads a {@code text/event-stream} response on a daemon thread into a queue of lines; waits are
     * bounded by {@link #WAIT}. A queue entry of {@code null}-marker means the server ended the stream.
     */
    private static final class SseStream {

        private static final String END = "\u0000end";

        private final HttpResponse<InputStream> response;
        private final ObjectMapper objectMapper;
        private final BlockingQueue<String> lines = new LinkedBlockingQueue<>();
        private final List<Frame> frames = new ArrayList<>();
        private final List<String> pending = new ArrayList<>();
        private boolean ended;

        SseStream(HttpResponse<InputStream> response, ObjectMapper objectMapper) {
            this.response = response;
            this.objectMapper = objectMapper;
            Thread reader = new Thread(this::pump, "sse-test-reader");
            reader.setDaemon(true);
            reader.start();
        }

        int status() {
            return response.statusCode();
        }

        String contentType() {
            return response.headers().firstValue(HttpHeaders.CONTENT_TYPE).orElse("");
        }

        List<Frame> seenFrames() {
            return frames;
        }

        Optional<String> awaitLine(Predicate<String> wanted) throws InterruptedException {
            long deadline = System.nanoTime() + WAIT.toNanos();
            while (true) {
                String line = next(deadline);
                if (line == null) {
                    return Optional.empty();
                }
                if (wanted.test(line)) {
                    return Optional.of(line);
                }
            }
        }

        Optional<Frame> awaitFrame(Predicate<Frame> wanted) throws Exception {
            long deadline = System.nanoTime() + WAIT.toNanos();
            while (true) {
                String line = next(deadline);
                if (line == null) {
                    return Optional.empty();
                }
                if (!line.isEmpty()) {
                    pending.add(line);
                    continue;
                }
                Frame frame = toFrame();
                if (frame != null) {
                    frames.add(frame);
                    if (wanted.test(frame)) {
                        return Optional.of(frame);
                    }
                }
            }
        }

        boolean awaitEnd(Duration timeout) throws InterruptedException {
            long deadline = System.nanoTime() + timeout.toNanos();
            while (!ended) {
                if (next(deadline) == null && !ended) {
                    return false;
                }
            }
            return true;
        }

        void close() {
            try {
                response.body().close();
            } catch (IOException ignored) {
                // the test is over either way
            }
        }

        /** Next line, or {@code null} on timeout or end of stream. */
        private String next(long deadline) throws InterruptedException {
            if (ended) {
                return null;
            }
            long left = deadline - System.nanoTime();
            String line = left <= 0 ? null : lines.poll(left, TimeUnit.NANOSECONDS);
            if (END.equals(line)) {
                ended = true;
                return null;
            }
            return line;
        }

        private Frame toFrame() throws IOException {
            String id = null;
            String event = null;
            StringBuilder data = new StringBuilder();
            for (String line : pending) {
                if (line.startsWith("id:")) {
                    id = line.substring(3).strip();
                } else if (line.startsWith("event:")) {
                    event = line.substring(6).strip();
                } else if (line.startsWith("data:")) {
                    data.append(line.substring(5).strip());
                }
            }
            pending.clear();
            return data.isEmpty() ? null : new Frame(id, event, objectMapper.readTree(data.toString()));
        }

        private void pump() {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    lines.add(line);
                }
            } catch (IOException closed) {
                // closed by the test
            } finally {
                lines.add(END);
            }
        }
    }
}
