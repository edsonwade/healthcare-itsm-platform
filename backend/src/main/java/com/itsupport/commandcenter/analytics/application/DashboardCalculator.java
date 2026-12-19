package com.itsupport.commandcenter.analytics.application;

import com.itsupport.commandcenter.analytics.application.DashboardReadPort.ResolutionRow;
import com.itsupport.commandcenter.analytics.application.DashboardReadPort.SlaRiskRow;
import com.itsupport.commandcenter.analytics.application.DashboardReadPort.TicketRow;
import com.itsupport.commandcenter.analytics.application.DashboardView.CommonProblem;
import com.itsupport.commandcenter.analytics.application.DashboardView.FrequentSolution;
import com.itsupport.commandcenter.analytics.application.DashboardView.MonthlyActivity;
import com.itsupport.commandcenter.analytics.application.DashboardView.ResolutionSummary;
import com.itsupport.commandcenter.analytics.application.DashboardView.SlaRisk;
import com.itsupport.commandcenter.analytics.application.DashboardView.SlaSummary;
import com.itsupport.commandcenter.analytics.application.DashboardView.TicketCounts;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The dashboard formulas, free of Spring and the database so each one is tested on its own.
 * Every method reads only the rows it is given.
 */
final class DashboardCalculator {

    static final int RANKED_LIMIT = 5;
    static final int SLA_RISK_LIMIT = 10;

    static final String RESOLVED = "RESOLVED";
    static final String ARCHIVED = "ARCHIVED";
    static final String WITHIN_SLA = "RESOLVED_WITHIN_SLA";
    static final String OUTSIDE_SLA = "RESOLVED_OUTSIDE_SLA";
    private static final Set<String> PENDING_ACTION = Set.of("NEW", "TO_DO", "REOPENED");

    private DashboardCalculator() {
    }

    static TicketCounts ticketCounts(List<TicketRow> tickets) {
        long investigating = 0;
        long resolved = 0;
        long reopened = 0;
        long pending = 0;
        for (TicketRow ticket : tickets) {
            String status = ticket.status();
            if ("IN_PROGRESS".equals(status)) {
                investigating++;
            }
            if (RESOLVED.equals(status) || (ARCHIVED.equals(status) && RESOLVED.equals(ticket.statusBeforeArchive()))) {
                resolved++;
            }
            if (ticket.reopened()) {
                reopened++;
            }
            if (PENDING_ACTION.contains(status)) {
                pending++;
            }
        }
        return new TicketCounts(tickets.size(), investigating, resolved, reopened, pending);
    }

    static SlaSummary slaSummary(List<SlaRiskRow> risks, List<ResolutionRow> resolutions) {
        long approaching = 0;
        long critical = 0;
        long breached = 0;
        for (SlaRiskRow risk : risks) {
            switch (risk.slaState()) {
                case "APPROACHING" -> approaching++;
                case "CRITICAL" -> {
                    approaching++;
                    critical++;
                }
                case "BREACHED" -> breached++;
                default -> { }
            }
        }
        long within = resolutions.stream().filter(r -> WITHIN_SLA.equals(r.slaOutcome())).count();
        long outside = resolutions.stream().filter(r -> OUTSIDE_SLA.equals(r.slaOutcome())).count();
        return new SlaSummary(approaching, critical, breached, within, outside, percent(within, within + outside));
    }

    static ResolutionSummary resolutionSummary(List<ResolutionRow> resolutions) {
        if (resolutions.isEmpty()) {
            return new ResolutionSummary(0, null);
        }
        long total = resolutions.stream().mapToLong(ResolutionRow::calendarSeconds).sum();
        long average = BigDecimal.valueOf(total)
                .divide(BigDecimal.valueOf(resolutions.size()), 0, RoundingMode.HALF_UP)
                .longValueExact();
        return new ResolutionSummary(resolutions.size(), average);
    }

    /** One entry per month from {@code first} to {@code last} inclusive, zeros included. */
    static List<MonthlyActivity> monthlyActivity(List<TicketRow> tickets, List<ResolutionRow> resolutions,
            YearMonth first, YearMonth last, ZoneId zone) {
        Map<YearMonth, long[]> months = new LinkedHashMap<>();
        for (YearMonth month = first; !month.isAfter(last); month = month.plusMonths(1)) {
            months.put(month, new long[2]);
        }
        for (TicketRow ticket : tickets) {
            long[] counts = months.get(monthOf(ticket.receivedAt(), zone));
            if (counts != null) {
                counts[0]++;
            }
        }
        for (ResolutionRow resolution : resolutions) {
            long[] counts = months.get(monthOf(resolution.resolvedAt(), zone));
            if (counts != null) {
                counts[1]++;
            }
        }
        List<MonthlyActivity> result = new ArrayList<>(months.size());
        months.forEach((month, counts) -> result.add(new MonthlyActivity(month, counts[0], counts[1])));
        return result;
    }

    static List<SlaRisk> slaRisks(List<SlaRiskRow> risks) {
        return risks.stream()
                .sorted(Comparator.comparing(SlaRiskRow::deadlineAt, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(SlaRiskRow::easyvistaReference))
                .limit(SLA_RISK_LIMIT)
                .map(r -> new SlaRisk(r.ticketId(), r.easyvistaReference(), r.subject(), r.priorityCode(),
                        r.slaState(), r.deadlineAt()))
                .toList();
    }

    /** Most frequent category/subcategory pairs; tickets without a category are left out. */
    static List<CommonProblem> commonProblems(List<TicketRow> tickets) {
        Map<List<String>, Long> counts = new HashMap<>();
        for (TicketRow ticket : tickets) {
            if (ticket.categoryName() != null) {
                counts.merge(Arrays.asList(ticket.categoryName(), ticket.subcategoryName()), 1L, Long::sum);
            }
        }
        return counts.entrySet().stream()
                .sorted(Map.Entry.<List<String>, Long>comparingByValue().reversed()
                        .thenComparing(e -> problemLabel(e.getKey()), String.CASE_INSENSITIVE_ORDER))
                .limit(RANKED_LIMIT)
                .map(e -> new CommonProblem(e.getKey().get(0), e.getKey().get(1), e.getValue()))
                .toList();
    }

    /**
     * Most frequent resolution summaries, ignoring case and spacing; each is shown as written in its
     * most recent resolution.
     */
    static List<FrequentSolution> frequentSolutions(List<ResolutionRow> resolutions) {
        Map<String, Long> counts = new HashMap<>();
        Map<String, ResolutionRow> latest = new HashMap<>();
        for (ResolutionRow resolution : resolutions) {
            String text = collapse(resolution.summary());
            if (text.isEmpty()) {
                continue;
            }
            String key = text.toLowerCase(Locale.ROOT);
            counts.merge(key, 1L, Long::sum);
            latest.merge(key, resolution,
                    (a, b) -> b.resolvedAt().isAfter(a.resolvedAt()) ? b : a);
        }
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry::getKey))
                .limit(RANKED_LIMIT)
                .map(e -> new FrequentSolution(collapse(latest.get(e.getKey()).summary()), e.getValue()))
                .toList();
    }

    /** {@code part / whole × 100} with one decimal, or {@code null} when {@code whole} is 0. */
    static BigDecimal percent(long part, long whole) {
        if (whole == 0) {
            return null;
        }
        return BigDecimal.valueOf(part * 100).divide(BigDecimal.valueOf(whole), 1, RoundingMode.HALF_UP);
    }

    private static YearMonth monthOf(Instant instant, ZoneId zone) {
        return YearMonth.from(instant.atZone(zone));
    }

    private static String problemLabel(List<String> key) {
        return key.get(1) == null ? key.get(0) : key.get(0) + " / " + key.get(1);
    }

    private static String collapse(String text) {
        return Objects.requireNonNullElse(text, "").strip().replaceAll("\\s+", " ");
    }
}
