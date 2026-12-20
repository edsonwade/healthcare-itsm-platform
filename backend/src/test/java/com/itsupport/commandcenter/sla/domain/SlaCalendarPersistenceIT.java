package com.itsupport.commandcenter.sla.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.itsupport.commandcenter.config.JpaConfig;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.support.MutableClock;
import com.itsupport.commandcenter.support.PostgresTestDatabase;
import jakarta.persistence.EntityManager;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * TASK-025: calendar entities on the real PostgreSQL schema (Flyway V5, Hibernate {@code validate}).
 * Stored columns are read back with plain JDBC; each test rolls back.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({JpaConfig.class, SlaCalendarPersistenceIT.TestClockConfig.class})
class SlaCalendarPersistenceIT {

    private static final Instant NOW = Instant.parse("2026-12-20T09:00:00Z");

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfig {
        @Bean
        MutableClock clock() {
            return new MutableClock(NOW);
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        PostgresTestDatabase.registerDataSource(registry);
    }

    private final BusinessCalendarRepository calendars;
    private final EntityManager entityManager;
    private final JdbcTemplate jdbc;
    private final UuidGenerator ids;

    @Autowired
    SlaCalendarPersistenceIT(BusinessCalendarRepository calendars, EntityManager entityManager, JdbcTemplate jdbc,
            MutableClock clock) {
        this.calendars = calendars;
        this.entityManager = entityManager;
        this.jdbc = jdbc;
        this.ids = new UuidGenerator(clock);
    }

    @Test
    void shouldStoreACalendarWithItsWindowsAndHolidaysAndLoadItBack() {
        BusinessCalendar office = BusinessCalendar.create(ids.next(), "Office " + ids.next(), "Europe/Lisbon", false);
        office.addWorkingHours(ids.next(), WorkingInterval.of(DayOfWeek.MONDAY, "14:00", "18:00"));
        office.addWorkingHours(ids.next(), WorkingInterval.of(DayOfWeek.MONDAY, "09:00", "13:00"));
        office.addWorkingHours(ids.next(), WorkingInterval.of(DayOfWeek.SUNDAY, "22:00", "24:00"));
        office.addHoliday(ids.next(), LocalDate.parse("2026-12-25"), "Christmas", true);
        office.addHoliday(ids.next(), LocalDate.parse("2026-12-08"), null, false);
        calendars.saveAndFlush(office);
        entityManager.clear();

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT zone_id, is_default, version, created_at, created_by FROM sla_calendars WHERE id = ?",
                office.getId());
        assertThat(row.get("zone_id")).isEqualTo("Europe/Lisbon");
        assertThat(row.get("is_default")).isEqualTo(false);
        assertThat(((Number) row.get("version")).longValue()).isZero();
        assertThat(row.get("created_by")).isNotNull();
        assertThat(jdbc.queryForList("SELECT day_of_week, start_seconds, end_seconds FROM sla_calendar_working_hours "
                + "WHERE calendar_id = ? ORDER BY day_of_week, start_seconds", office.getId()))
                .extracting(r -> r.get("day_of_week") + "/" + r.get("start_seconds") + "/" + r.get("end_seconds"))
                .containsExactly("1/32400/46800", "1/50400/64800", "7/79200/86400");

        BusinessCalendar loaded = calendars.findById(office.getId()).orElseThrow();
        SlaCalendar engine = loaded.toSlaCalendar();
        assertThat(engine.intervals()).hasSize(3);
        assertThat(engine.isHoliday(LocalDate.parse("2027-12-25"))).isTrue();
        assertThat(engine.isHoliday(LocalDate.parse("2027-12-08"))).isFalse();
        assertThat(loaded.getHolidays()).extracting(CalendarHoliday::getDescription)
                .containsExactly(null, "Christmas");
        assertThat(loaded.getWorkingHours().get(0).getUpdatedAt()).isNotNull();
        assertThat(loaded.getWorkingHours().get(0).getUpdatedBy()).isNotNull();
        assertThat(loaded.getHolidays().get(0).getUpdatedAt()).isNotNull();
        assertThat(loaded.getHolidays().get(0).getUpdatedBy()).isNotNull();
    }

    @Test
    void shouldDeleteARemovedWindowAndHolidayAndBumpTheCalendarVersionOnEdit() {
        BusinessCalendar office = BusinessCalendar.create(ids.next(), "Office " + ids.next(), "Europe/Lisbon", false);
        CalendarWorkingHours monday = office.addWorkingHours(ids.next(),
                WorkingInterval.of(DayOfWeek.MONDAY, "09:00", "18:00"));
        CalendarHoliday christmas = office.addHoliday(ids.next(), LocalDate.parse("2026-12-25"), null, true);
        calendars.saveAndFlush(office);
        entityManager.clear();

        BusinessCalendar loaded = calendars.findById(office.getId()).orElseThrow();
        loaded.removeWorkingHours(monday.getId());
        loaded.removeHoliday(christmas.getId());
        loaded.rename("Renamed " + ids.next());
        calendars.saveAndFlush(loaded);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sla_calendar_working_hours WHERE calendar_id = ?",
                Integer.class, office.getId())).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sla_calendar_holidays WHERE calendar_id = ?",
                Integer.class, office.getId())).isZero();
        assertThat(jdbc.queryForObject("SELECT version FROM sla_calendars WHERE id = ?", Long.class, office.getId()))
                .isEqualTo(1L);
    }

    @Test
    void shouldFindTheDefaultCalendarAndAllowOnlyOne() {
        jdbc.update("UPDATE sla_calendars SET is_default = false WHERE is_default");
        BusinessCalendar main = BusinessCalendar.create(ids.next(), "Main " + ids.next(), "UTC", true);
        calendars.saveAndFlush(main);

        assertThat(calendars.findByDefaultCalendarTrue()).map(BusinessCalendar::getId).contains(main.getId());
        assertThat(calendars.existsByNameIgnoreCase(main.getName().toUpperCase())).isTrue();

        BusinessCalendar second = BusinessCalendar.create(ids.next(), "Second " + ids.next(), "UTC", true);
        assertThatThrownBy(() -> calendars.saveAndFlush(second))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
