package com.itsupport.commandcenter.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.analytics.application.PerformanceQueryService;
import com.itsupport.commandcenter.analytics.application.PerformanceSnapshotJob;
import com.itsupport.commandcenter.analytics.application.PerformanceTrendQueryService;
import com.itsupport.commandcenter.analytics.application.PerformanceTrendView;
import com.itsupport.commandcenter.analytics.application.PerformanceTrendView.Directions;
import com.itsupport.commandcenter.analytics.application.PerformanceTrendView.Point;
import com.itsupport.commandcenter.analytics.application.PerformanceView;
import com.itsupport.commandcenter.analytics.application.PerformanceView.PeriodCount;
import com.itsupport.commandcenter.analytics.application.PerformanceView.PriorityCompliance;
import com.itsupport.commandcenter.analytics.application.PerformanceView.Quality;
import com.itsupport.commandcenter.analytics.application.PerformanceView.Resolution;
import com.itsupport.commandcenter.analytics.application.PerformanceView.ScorePart;
import com.itsupport.commandcenter.analytics.application.ScoreConfigCommandService;
import com.itsupport.commandcenter.analytics.application.ScoreConfigQueryService;
import com.itsupport.commandcenter.analytics.application.ScoreConfigView;
import com.itsupport.commandcenter.analytics.application.command.PublishScoreConfigCommand;
import com.itsupport.commandcenter.analytics.application.query.PerformanceQuery;
import com.itsupport.commandcenter.analytics.application.query.PerformanceQuery.ResolutionStatus;
import com.itsupport.commandcenter.analytics.application.query.TrendQuery;
import com.itsupport.commandcenter.analytics.application.query.TrendQuery.PeriodLength;
import com.itsupport.commandcenter.catalog.application.CatalogCommandService;
import com.itsupport.commandcenter.catalog.application.command.CreateCategoryCommand;
import com.itsupport.commandcenter.identity.domain.Analyst;
import com.itsupport.commandcenter.identity.domain.AnalystRepository;
import com.itsupport.commandcenter.identity.domain.AppUser;
import com.itsupport.commandcenter.identity.domain.AppUserRepository;
import com.itsupport.commandcenter.identity.domain.Role;
import com.itsupport.commandcenter.resolution.application.ReopenTicketService;
import com.itsupport.commandcenter.resolution.application.command.ReopenTicketCommand;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.sla.application.SlaEvaluationJob;
import com.itsupport.commandcenter.sla.application.SlaPolicyCommandService;
import com.itsupport.commandcenter.sla.application.command.PublishSlaPolicyCommand;
import com.itsupport.commandcenter.support.MutableClock;
import com.itsupport.commandcenter.ticket.application.TicketCommandService;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import com.itsupport.commandcenter.ticket.application.command.ChangeTicketStatusCommand;
import com.itsupport.commandcenter.ticket.application.command.RegisterTicketCommand;
import com.itsupport.commandcenter.ticket.domain.TicketStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * TASK-042 and TASK-043 on the full application and one vendor's database. The tickets go through the real
 * services with a clock the test moves; each test has its own category and reads only that.
 */
@SpringBootTest
@Import(AbstractPerformanceIT.TestClockConfig.class)
abstract class AbstractPerformanceIT {

    private static final Instant START = Instant.parse("2026-10-05T10:00:00Z");

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(START);
        }
    }

    @Autowired
    private PerformanceQueryService performance;
    @Autowired
    private ScoreConfigCommandService weights;
    @Autowired
    private ScoreConfigQueryService publishedWeights;
    @Autowired
    private PerformanceSnapshotJob snapshotJob;
    @Autowired
    private PerformanceTrendQueryService trends;
    @Autowired
    private TicketCommandService tickets;
    @Autowired
    private TicketQueryService ticketQueries;
    @Autowired
    private ReopenTicketService reopening;
    @Autowired
    private SlaPolicyCommandService policies;
    @Autowired
    private SlaEvaluationJob slaJob;
    @Autowired
    private CatalogCommandService catalog;
    @Autowired
    private AppUserRepository users;
    @Autowired
    private AnalystRepository analysts;
    @Autowired
    private MutableClock clock;

    final List<UUID> ticketIds = new ArrayList<>();
    final List<UUID> policyIds = new ArrayList<>();
    final List<UUID> configIds = new ArrayList<>();
    final List<UUID> userIds = new ArrayList<>();
    UUID userId;
    UUID analystId;
    UUID categoryId;

    @BeforeEach
    void signIn() {
        clock.set(START);
        userId = newUser(Role.OWNER);
        String name = "perf-" + userId.toString().substring(0, 8);
        analystId = analysts.saveAndFlush(Analyst.create(UUID.randomUUID(), userId, name, null, null)).getId();
        signInAs("OWNER", name);
        categoryId = catalog.createCategory(new CreateCategoryCommand(null, name, null, 1)).id();
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    // ---------------------------------------------------------------- metrics and score

    /**
     * Target of P3: one hour; P5 has none.
     *
     * <pre>
     * A P3 "Old"         October   resolved after 30 min
     * B P3 "VPN down"    10 Nov    resolved after 2 h (breached 11:00); reopened 5 Dec, in progress
     * C P3 "vpn  DOWN"   10 Nov    resolved after 30 min; reopened 20 Nov, resolved after 30 min
     * D P3 "Other"       30 Nov 23:30, never resolved: breached 1 Dec 00:30
     * E P5 "Printer"     2 Dec     resolved after 1 h by the analyst
     * Now: 5 Dec 10:50, 50 minutes into the second hour-long target of B.
     * </pre>
     */
    @Test
    void shouldMeasureAPeriodAndExplainItsScore() {
        policy("P3", 3600);
        ScoreConfigView config = publish("0.3", "0.2", "0.2", "0.2", "0.1");
        seed();

        PerformanceView november = performance(november(), null, null, null);

        assertThat(november.resolution()).isEqualTo(new Resolution(2, 3, 3600L, 1800L, 1800L, 2, 1));
        assertThat(november.sla().compliancePct()).isEqualByComparingTo("66.67");
        assertThat(november.sla().breaches()).isEqualTo(1);
        assertThat(november.sla().openBreached()).isEqualTo(1);
        assertThat(november.sla().openApproaching()).isEqualTo(1);
        assertThat(november.sla().averageConsumptionPct()).isEqualByComparingTo("100");
        assertThat(november.sla().byPriority())
                .contains(new PriorityCompliance("P3", 2, 1, new BigDecimal("66.67")));
        // B came back only in December, so in November its resolution still held.
        assertThat(november.quality()).isEqualTo(new Quality(1, new BigDecimal("50.00"), 1, new BigDecimal("66.67"),
                new BigDecimal("33.33")));
        assertThat(november.workload().assigned()).isEqualTo(2);
        assertThat(november.workload().underInvestigation()).isEqualTo(1);
        assertThat(november.workload().waiting()).isZero();
        assertThat(november.workload().resolvedPerMonth())
                .containsExactly(new PeriodCount(LocalDate.parse("2026-11-01"), 3));
        assertThat(november.workload().resolvedPerWeek()).filteredOn(week -> week.count() > 0).containsExactly(
                new PeriodCount(LocalDate.parse("2026-11-09"), 2), new PeriodCount(LocalDate.parse("2026-11-16"), 1));

        assertThat(november.score().configVersion()).isEqualTo(config.configVersion());
        assertThat(november.score().overall()).isEqualByComparingTo("66.67");
        assertParts(november, "SLA 0.3 66.67 20", "RESOLUTION 0.2 100 20", "QUALITY 0.2 50 10",
                "EFFECTIVENESS 0.2 33.33 6.67", "WORKLOAD 0.1 100 10");

        // The breach of D counts in December, although nobody resolved it.
        PerformanceView december = performance(month("2026-12-01", "2026-12-31"), null, null, null);
        assertThat(december.to()).isEqualTo("2026-12-05");
        assertThat(december.sla().breaches()).isEqualTo(1);
        assertThat(december.sla().compliancePct()).isNull();
        assertThat(december.score().overall()).isEqualByComparingTo("50");
        assertParts(december, "SLA 0.3 0 0", "RESOLUTION 0.2 - -", "QUALITY 0.2 50 12.5",
                "EFFECTIVENESS 0.2 100 25", "WORKLOAD 0.1 100 12.5");
    }

    @Test
    void shouldApplyEveryFilter() {
        policy("P3", 3600);
        seed();
        LocalDate[] december = month("2026-12-01", "2026-12-05");

        assertThat(performance(december, Set.of("P5"), null, null).resolution().resolutions()).isEqualTo(1);
        assertThat(performance(december, Set.of("P1", "P2"), null, null).resolution().resolutions()).isZero();
        assertThat(performance(december, null, analystId, null).resolution().resolutions()).isEqualTo(1);
        assertThat(performance(december, null, UUID.randomUUID(), null).resolution().resolutions()).isZero();
        // C is resolved now, B is not.
        assertThat(performance(november(), null, null, ResolutionStatus.RESOLVED).resolution().resolutions())
                .isEqualTo(2);
        assertThat(performance(november(), null, null, ResolutionStatus.UNRESOLVED).resolution().resolutions())
                .isEqualTo(1);

        PerformanceView elsewhere = performance.performance(new PerformanceQuery(userId, november()[0], november()[1],
                null, null, UUID.randomUUID(), null));
        assertThat(elsewhere.resolution().resolutions()).isZero();
        assertThat(elsewhere.sla().breaches()).isZero();
        assertThat(elsewhere.workload().assigned()).isZero();
        assertThat(elsewhere.quality().reopenedTickets()).isZero();
    }

    // ---------------------------------------------------------------- AC-1: weights

    @Test
    void shouldPublishWeightsAsANewVersion() {
        ScoreConfigView first = publish("0.3", "0.2", "0.2", "0.2", "0.1");
        ScoreConfigView second = publish("0.3333", "0.3333", "0.3334", "0", "0");

        assertThat(second.configVersion()).isEqualTo(first.configVersion() + 1);
        assertThat(publishedWeights.active()).contains(second);
        assertThat(second.effectiveFrom()).isEqualTo(START);
        assertThat(publishedWeights.versions()).filteredOn(version -> version.id().equals(first.id()))
                .singleElement().satisfies(version -> {
                    assertThat(version.active()).isFalse();
                    assertThat(version.slaWeight()).isEqualByComparingTo("0.3");
                    assertThat(version.p1Weight()).isEqualTo(5);
                });
    }

    @Test
    void shouldRefuseWeightsThatDoNotAddUpToOneAndKeepTheActiveOnes() {
        ScoreConfigView active = publish("0.3", "0.2", "0.2", "0.2", "0.1");

        assertThatThrownBy(() -> publish("0.3", "0.2", "0.2", "0.2", "0.2"))
                .isInstanceOf(DomainRuleViolationException.class).hasMessageContaining("add up to 1");
        assertThatThrownBy(() -> weights.publish(new PublishScoreConfigCommand(null, BigDecimal.ONE, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, 5, 4, 3, 2, 1))).isInstanceOf(DomainRuleViolationException.class);
        signInAs("ANALYST", "analyst");
        assertThatThrownBy(() -> publish("0.3", "0.2", "0.2", "0.2", "0.1")).isInstanceOf(AccessDeniedException.class);

        assertThat(publishedWeights.active()).contains(active);
    }

    // ---------------------------------------------------------------- TASK-043: snapshots and trends

    @Test
    void shouldNeverRewritePastSnapshotsWhenTheWeightsChange() {
        policy("P3", 3600);
        ScoreConfigView first = publish("0.3", "0.2", "0.2", "0.2", "0.1");
        seedMonths();

        assertThat(snapshotJob.runOnce().failed()).isZero();
        PerformanceTrendView before = trend(PeriodLength.MONTH, analystId);
        PerformanceTrendView everyoneBefore = trend(PeriodLength.MONTH, null);

        // October is the first month with work, so there is nothing to compare its volume with.
        assertThat(before.points()).map(AbstractPerformanceIT::summary).containsExactly(
                "2026-10-01 v" + first.configVersion() + " 100: 100 100 100 100 -",
                "2026-11-01 v" + first.configVersion() + " 60: 0 50 100 100 100");
        assertThat(before.points().getLast().to()).isEqualTo("2026-11-30");
        assertThat(before.points().getLast().breaches()).isEqualTo(1);
        assertThat(before.points().getLast().medianSeconds()).isEqualTo(7200);
        assertThat(before.directions())
                .isEqualTo(new Directions("FALLING", "FALLING", "FALLING", "RISING", "STABLE"));
        assertThat(trend(PeriodLength.WEEK, analystId).points()).extracting(Point::from)
                .containsExactly(LocalDate.parse("2026-10-05"), LocalDate.parse("2026-11-09"));
        assertThat(everyoneBefore.points()).isNotEmpty();

        // With these weights November would score 0 instead of 60.
        ScoreConfigView second = publish("1", "0", "0", "0", "0");
        UUID c = register("December", "P3", "2026-12-12T10:00:00Z");
        resolve(c, "2026-12-12T10:30:00Z");
        clock.set(Instant.parse("2027-01-05T10:00:00Z"));
        assertThat(snapshotJob.runOnce().created()).isPositive();

        List<Point> after = trend(PeriodLength.MONTH, analystId).points();
        assertThat(after).hasSize(3).startsWith(before.points().toArray(Point[]::new));
        assertThat(summary(after.getLast()))
                .isEqualTo("2026-12-01 v" + second.configVersion() + " 100: 100 100 100 100 100");
        assertThat(trend(PeriodLength.MONTH, null).points())
                .startsWith(everyoneBefore.points().toArray(Point[]::new));

        assertThat(snapshotJob.runOnce()).isEqualTo(new PerformanceSnapshotJob.Result(0, 0));
    }

    // ---------------------------------------------------------------- fixture

    /** October: resolved in time. November: resolved after 2 h, an hour late. Now: 5 December. */
    void seedMonths() {
        signInAs("OWNER", userId.toString());
        UUID a = register("October", "P3", "2026-10-05T10:00:00Z");
        resolve(a, "2026-10-05T10:30:00Z");
        UUID b = register("November", "P3", "2026-11-10T10:00:00Z");
        resolve(b, "2026-11-10T12:00:00Z");
        clock.set(Instant.parse("2026-12-05T10:00:00Z"));
    }

    private PerformanceTrendView trend(PeriodLength length, UUID analyst) {
        return trends.trends(new TrendQuery(userId, length, LocalDate.parse("2026-10-01"),
                LocalDate.parse("2026-12-31"), analyst));
    }

    /** "month version score: SLA resolution quality effectiveness workload", "-" for none. */
    private static String summary(Point point) {
        PerformanceTrendView.Components c = point.components();
        return point.from() + " v" + point.configVersion() + " " + plain(point.overallScore()) + ": " + plain(c.sla())
                + " " + plain(c.resolution()) + " " + plain(c.quality()) + " " + plain(c.effectiveness()) + " "
                + plain(c.workload());
    }

    UUID newUser(Role role) {
        UUID id = UUID.randomUUID();
        String name = "perf-" + id.toString().substring(0, 8);
        users.saveAndFlush(AppUser.create(id, name, "not-a-real-hash", name, role, "UTC", false));
        userIds.add(id);
        return id;
    }

    private void seed() {
        UUID a = register("Old", "P3", "2026-10-05T10:00:00Z");
        resolve(a, "2026-10-05T10:30:00Z");
        UUID b = register("VPN down", "P3", "2026-11-10T10:00:00Z");
        UUID c = register("vpn  DOWN", "P3", "2026-11-10T10:00:00Z");
        resolve(c, "2026-11-10T10:30:00Z");
        resolve(b, "2026-11-10T12:00:00Z");
        reopen(c, "2026-11-20T10:00:00Z");
        resolve(c, "2026-11-20T10:30:00Z");
        register("Other", "P3", "2026-11-30T23:30:00Z");
        UUID e = register("Printer", "P5", "2026-12-02T10:00:00Z");
        signInAs("OWNER", userId.toString());
        resolve(e, "2026-12-02T11:00:00Z");
        signInAs("OWNER", "perf");
        reopen(b, "2026-12-05T10:00:00Z");
        move(b, TicketStatus.IN_PROGRESS, "2026-12-05T10:05:00Z");
        clock.set(Instant.parse("2026-12-05T10:50:00Z"));
        slaJob.runOnce();
    }

    private UUID register(String subject, String priority, String at) {
        clock.set(Instant.parse(at));
        UUID id = tickets.register(new RegisterTicketCommand("EV-" + UUID.randomUUID().toString().substring(0, 13),
                subject, priority, Instant.parse(at), null, null, null, categoryId, null, List.of(), null, null)).id();
        ticketIds.add(id);
        return id;
    }

    private void resolve(UUID ticket, String at) {
        move(ticket, TicketStatus.RESOLVED, at);
    }

    private void move(UUID ticket, TicketStatus status, String at) {
        clock.set(Instant.parse(at));
        tickets.changeStatus(new ChangeTicketStatusCommand(ticket, ticketQueries.ticket(ticket).version(), status,
                "to " + status, null));
    }

    private void reopen(UUID ticket, String at) {
        clock.set(Instant.parse(at));
        reopening.reopen(new ReopenTicketCommand(ticket, ticketQueries.ticket(ticket).version(), "Back again", null));
    }

    void policy(String priority, long target) {
        policyIds.add(policies.publish(new PublishSlaPolicyCommand(priority, null, "CALENDAR", null, target, false, 75,
                90, List.of())).id());
    }

    ScoreConfigView publish(String sla, String resolution, String quality, String effectiveness,
            String workload) {
        ScoreConfigView config = weights.publish(new PublishScoreConfigCommand(new BigDecimal(sla),
                new BigDecimal(resolution), new BigDecimal(quality), new BigDecimal(effectiveness),
                new BigDecimal(workload), 5, 4, 3, 2, 1));
        configIds.add(config.id());
        return config;
    }

    private PerformanceView performance(LocalDate[] days, Set<String> priorities, UUID analyst,
            ResolutionStatus status) {
        return performance.performance(new PerformanceQuery(userId, days[0], days[1], priorities, analyst, categoryId,
                status));
    }

    private static LocalDate[] november() {
        return month("2026-11-01", "2026-11-30");
    }

    private static LocalDate[] month(String from, String to) {
        return new LocalDate[] {LocalDate.parse(from), LocalDate.parse(to)};
    }

    /** Each part as "component weight value contribution", "-" for none. */
    private static void assertParts(PerformanceView view, String... expected) {
        assertThat(view.score().breakdown()).map(AbstractPerformanceIT::describe).containsExactly(expected);
    }

    private static String describe(ScorePart part) {
        return part.component() + " " + plain(part.weight()) + " " + plain(part.value()) + " "
                + plain(part.contribution());
    }

    private static String plain(BigDecimal value) {
        return value == null ? "-" : value.signum() == 0 ? "0" : value.stripTrailingZeros().toPlainString();
    }

    private static void signInAs(String role, String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "ES256").subject(subject).build();
        SecurityContextHolder.getContext().setAuthentication(
                new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }
}
