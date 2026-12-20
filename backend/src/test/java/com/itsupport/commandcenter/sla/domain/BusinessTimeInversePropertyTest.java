package com.itsupport.commandcenter.sla.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * TASK-025 property check (sla-engine skill, SLA_ARCHITECTURE.md §10):
 * {@code businessSecondsBetween(a, addBusinessSeconds(a, s)) == s} for random starts and amounts.
 *
 * <p>Seed {@value #SEED} (fixed, so a failure is reproducible). Starts are spread over
 * 2026-01-01..2028-12-31, which includes six DST transitions in Lisbon and New York, the holidays
 * of the calendars below and two year changes; amounts go up to 30 calendar days of seconds.
 * Instants keep a random millisecond part, so sub-second precision is covered too.
 */
class BusinessTimeInversePropertyTest {

    static final long SEED = 20261220L;
    private static final int SAMPLES = 2_000;
    private static final long FROM = Instant.parse("2026-01-01T00:00:00Z").getEpochSecond();
    private static final long TO = Instant.parse("2028-12-31T00:00:00Z").getEpochSecond();
    private static final long MAX_AMOUNT = 30L * 24 * 3600;

    private final BusinessTimeCalculator calculator = new BusinessTimeCalculator();

    static Map<String, SlaCalendar> calendars() {
        ZoneId lisbon = ZoneId.of("Europe/Lisbon");
        return Map.of(
                "office Lisbon with lunch break and holidays", BusinessTimeCalculatorTest.office(),
                "24/7 Lisbon", BusinessTimeCalculatorTest.allDay(lisbon),
                "night shift across the DST hours", SlaCalendar.of(lisbon, List.of(
                        WorkingInterval.of(DayOfWeek.SATURDAY, "22:00", "24:00"),
                        WorkingInterval.of(DayOfWeek.SUNDAY, "00:00", "03:30"),
                        WorkingInterval.of(DayOfWeek.WEDNESDAY, "00:45", "01:30")), List.of()),
                "New York weekdays", SlaCalendar.of(ZoneId.of("America/New_York"), List.of(
                        WorkingInterval.of(DayOfWeek.MONDAY, "08:00", "12:00"),
                        WorkingInterval.of(DayOfWeek.MONDAY, "12:00", "17:00"),
                        WorkingInterval.of(DayOfWeek.THURSDAY, "09:00", "17:00")),
                        List.of(new Holiday(LocalDate.parse("2027-07-04"), true))));
    }

    static List<String> calendarNames() {
        return List.copyOf(calendars().keySet());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("calendarNames")
    void shouldGiveBackExactlyTheAddedBusinessSeconds(String name) {
        SlaCalendar calendar = calendars().get(name);
        SplittableRandom random = new SplittableRandom(SEED ^ name.hashCode());

        for (int i = 0; i < SAMPLES; i++) {
            Instant start = Instant.ofEpochSecond(random.nextLong(FROM, TO), random.nextInt(1000) * 1_000_000L);
            long seconds = random.nextLong(0, MAX_AMOUNT + 1);

            Instant end = calculator.addBusinessSeconds(start, seconds, calendar);

            assertThat(end).as("sample %d: %s + %d s", i, start, seconds).isAfterOrEqualTo(start);
            assertThat(calculator.businessSecondsBetween(start, end, calendar))
                    .as("sample %d: between(%s, %s)", i, start, end)
                    .isEqualTo(seconds);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("calendarNames")
    void shouldNeverReachTheTargetBeforeTheReturnedInstant(String name) {
        SlaCalendar calendar = calendars().get(name);
        SplittableRandom random = new SplittableRandom(SEED + name.hashCode());

        for (int i = 0; i < SAMPLES / 4; i++) {
            Instant start = Instant.ofEpochSecond(random.nextLong(FROM, TO));
            long seconds = random.nextLong(1, MAX_AMOUNT + 1);

            Instant end = calculator.addBusinessSeconds(start, seconds, calendar);

            // The deadline is the earliest such instant: one second earlier, less has been consumed.
            assertThat(calculator.businessSecondsBetween(start, end.minusSeconds(1), calendar))
                    .as("sample %d", i)
                    .isLessThan(seconds);
        }
    }
}
