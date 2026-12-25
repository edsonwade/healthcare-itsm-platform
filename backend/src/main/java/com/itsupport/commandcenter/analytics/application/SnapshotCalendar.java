package com.itsupport.commandcenter.analytics.application;

import com.itsupport.commandcenter.analytics.domain.SnapshotPeriodType;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Where weeks and months of the snapshots begin and end. They are shared by every user, so their days
 * are read in one time zone, {@code app.analytics.snapshot-zone} (UTC by default), not in the user's.
 */
@Component
class SnapshotCalendar {

    private final ZoneId zone;
    private final Clock clock;

    SnapshotCalendar(@Value("${app.analytics.snapshot-zone:UTC}") ZoneId zone, Clock clock) {
        this.zone = zone;
        this.clock = clock;
    }

    ZoneId zone() {
        return zone;
    }

    LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), zone);
    }

    /** Start of the most recent period that is over. */
    LocalDate lastClosed(SnapshotPeriodType type) {
        return type.plus(type.startOf(today()), -1);
    }
}
