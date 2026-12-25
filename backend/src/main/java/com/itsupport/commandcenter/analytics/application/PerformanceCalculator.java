package com.itsupport.commandcenter.analytics.application;

import static com.itsupport.commandcenter.analytics.domain.ScoreCalculator.percent;

import com.itsupport.commandcenter.analytics.application.PerformanceView.PeriodCount;
import com.itsupport.commandcenter.analytics.application.PerformanceView.PriorityCompliance;
import com.itsupport.commandcenter.analytics.application.PerformanceView.Quality;
import com.itsupport.commandcenter.analytics.application.PerformanceView.Resolution;
import com.itsupport.commandcenter.analytics.application.PerformanceView.Sla;
import com.itsupport.commandcenter.analytics.application.PerformanceView.Workload;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort.OpenTickets;
import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort.ResolvedCycle;
import com.itsupport.commandcenter.analytics.domain.PerformancePeriod;
import com.itsupport.commandcenter.analytics.domain.ScoreInputs;
import com.itsupport.commandcenter.analytics.domain.ScoreInputs.SlaTally;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** The formulas of Doc §3.11 over rows already read, free of Spring and the database. */
final class PerformanceCalculator {

    static final List<String> PRIORITIES = List.of("P1", "P2", "P3", "P4", "P5");

    private static final String WITHIN = "RESOLVED_WITHIN_SLA";
    private static final String OUTSIDE = "RESOLVED_OUTSIDE_SLA";
    private static final int RATIO_SCALE = 6;

    private PerformanceCalculator() {
    }

    static Resolution resolution(List<ResolvedCycle> cycles) {
        List<Long> seconds = cycles.stream().map(ResolvedCycle::calendarSeconds).sorted().toList();
        return new Resolution(ticketsOf(cycles).size(), cycles.size(), average(seconds), median(seconds),
                seconds.isEmpty() ? null : seconds.getFirst(), count(cycles, WITHIN), count(cycles, OUTSIDE));
    }

    static Sla sla(List<ResolvedCycle> cycles, Map<String, Long> breaches, List<OpenTickets> open) {
        List<PriorityCompliance> byPriority = PRIORITIES.stream().map(priority -> {
            List<ResolvedCycle> own = cycles.stream().filter(c -> priority.equals(c.priorityCode())).toList();
            long within = count(own, WITHIN);
            long outside = count(own, OUTSIDE);
            return new PriorityCompliance(priority, within, outside, percent(within, within + outside));
        }).toList();
        long within = count(cycles, WITHIN);
        return new Sla(percent(within, within + count(cycles, OUTSIDE)),
                breaches.values().stream().mapToLong(Long::longValue).sum(),
                sum(open, tickets -> "BREACHED".equals(tickets.slaState())),
                sum(open, tickets -> "APPROACHING".equals(tickets.slaState())
                        || "CRITICAL".equals(tickets.slaState())),
                averageConsumption(consumptionRatios(cycles)), byPriority);
    }

    /** @param end end of the period: a later reopening does not change its figures */
    static Quality quality(List<ResolvedCycle> cycles, Set<UUID> reopened, List<String> subjects, Instant end) {
        return new Quality(reopened.size(), percent(reopened.size(), activeTickets(cycles, reopened)),
                repeatedIncidents(subjects), percent(cycles.stream().filter(c -> holds(c, end)).count(), cycles.size()),
                percent(firstTime(cycles, end), cycles.size()));
    }

    static Workload workload(List<OpenTickets> open, List<ResolvedCycle> cycles, PerformancePeriod period,
            ZoneId zone) {
        return new Workload(sum(open, tickets -> true), sum(open, tickets -> "IN_PROGRESS".equals(tickets.status())),
                sum(open, tickets -> "WAITING".equals(tickets.status())),
                countBy(cycles, period, zone, day -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
                        start -> start.plusWeeks(1)),
                countBy(cycles, period, zone, day -> day.withDayOfMonth(1), start -> start.plusMonths(1)));
    }

    static ScoreInputs scoreInputs(List<ResolvedCycle> cycles, Map<String, Long> breaches, Set<UUID> reopened,
            BigDecimal baseline, Instant end) {
        Map<String, SlaTally> tallies = new TreeMap<>();
        for (String priority : PRIORITIES) {
            long met = cycles.stream()
                    .filter(c -> priority.equals(c.priorityCode()) && WITHIN.equals(c.slaOutcome())).count();
            tallies.put(priority, new SlaTally(met, breaches.getOrDefault(priority, 0L)));
        }
        return new ScoreInputs(tallies, consumptionRatios(cycles), activeTickets(cycles, reopened), reopened.size(),
                cycles.size(), firstTime(cycles, end), baseline);
    }

    /**
     * Tickets whose subject, ignoring case and spacing, an earlier ticket of the period already had:
     * three alike count as two repetitions.
     */
    static long repeatedIncidents(List<String> subjects) {
        Set<String> seen = new HashSet<>();
        return subjects.stream()
                .map(subject -> subject.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT))
                .filter(subject -> !seen.add(subject)).count();
    }

    private static List<BigDecimal> consumptionRatios(List<ResolvedCycle> cycles) {
        return cycles.stream().filter(c -> c.targetSeconds() != null && c.consumedSeconds() != null)
                .map(c -> BigDecimal.valueOf(c.consumedSeconds())
                        .divide(BigDecimal.valueOf(c.targetSeconds()), RATIO_SCALE, RoundingMode.HALF_UP))
                .toList();
    }

    private static BigDecimal averageConsumption(List<BigDecimal> ratios) {
        return ratios.isEmpty() ? null : ratios.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(ratios.size()), 2, RoundingMode.HALF_UP);
    }

    private static Long average(List<Long> values) {
        return values.isEmpty() ? null
                : BigDecimal.valueOf(values.stream().mapToLong(Long::longValue).sum())
                        .divide(BigDecimal.valueOf(values.size()), 0, RoundingMode.HALF_UP).longValueExact();
    }

    private static Long median(List<Long> sorted) {
        if (sorted.isEmpty()) {
            return null;
        }
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(middle) : average(sorted.subList(middle - 1, middle + 1));
    }

    private static long firstTime(List<ResolvedCycle> cycles, Instant end) {
        return cycles.stream().filter(c -> c.cycleNumber() == 1 && holds(c, end)).count();
    }

    private static boolean holds(ResolvedCycle cycle, Instant end) {
        return cycle.reopenedAt() == null || !cycle.reopenedAt().isBefore(end);
    }

    private static long activeTickets(List<ResolvedCycle> cycles, Set<UUID> reopened) {
        Set<UUID> tickets = ticketsOf(cycles);
        tickets.addAll(reopened);
        return tickets.size();
    }

    private static Set<UUID> ticketsOf(List<ResolvedCycle> cycles) {
        Set<UUID> tickets = new HashSet<>();
        cycles.forEach(cycle -> tickets.add(cycle.ticketId()));
        return tickets;
    }

    private static long count(List<ResolvedCycle> cycles, String outcome) {
        return cycles.stream().filter(c -> outcome.equals(c.slaOutcome())).count();
    }

    private static long sum(List<OpenTickets> open, Predicate<OpenTickets> which) {
        return open.stream().filter(which).mapToLong(OpenTickets::count).sum();
    }

    private static List<PeriodCount> countBy(List<ResolvedCycle> cycles, PerformancePeriod period, ZoneId zone,
            UnaryOperator<LocalDate> startOf, UnaryOperator<LocalDate> next) {
        Map<LocalDate, Long> counts = new TreeMap<>();
        for (LocalDate start = startOf.apply(period.from()); !start.isAfter(period.to()); start = next.apply(start)) {
            counts.put(start, 0L);
        }
        cycles.forEach(c -> counts.merge(startOf.apply(LocalDate.ofInstant(c.resolvedAt(), zone)), 1L, Long::sum));
        List<PeriodCount> result = new ArrayList<>(counts.size());
        counts.forEach((start, count) -> result.add(new PeriodCount(start, count)));
        return result;
    }
}
