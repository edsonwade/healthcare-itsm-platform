package com.itsupport.commandcenter.analytics.application;

import com.itsupport.commandcenter.analytics.application.port.PerformanceReadPort.TicketFilter;
import com.itsupport.commandcenter.analytics.application.query.PerformanceQuery;
import com.itsupport.commandcenter.analytics.domain.PerformancePeriod;
import com.itsupport.commandcenter.analytics.domain.PerformanceScoreConfigRepository;
import com.itsupport.commandcenter.identity.application.CurrentUserQueryService;
import com.itsupport.commandcenter.identity.application.CurrentUserView;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code GetPerformance} (APPLICATION_ARCHITECTURE.md): the figures of Doc §3.11 for a period and the
 * explainable score of ADR-016, computed with the weights in force.
 */
@Service
@Transactional(readOnly = true)
public class PerformanceQueryService {

    static final int MAX_YEARS = 5;

    private final PerformanceMeter meter;
    private final PerformanceScoreConfigRepository configs;
    private final CurrentUserQueryService currentUsers;
    private final PerformanceAccess access;
    private final Clock clock;

    PerformanceQueryService(PerformanceMeter meter, PerformanceScoreConfigRepository configs,
            CurrentUserQueryService currentUsers, PerformanceAccess access, Clock clock) {
        this.meter = meter;
        this.configs = configs;
        this.currentUsers = currentUsers;
        this.access = access;
        this.clock = clock;
    }

    public PerformanceView performance(PerformanceQuery query) {
        CurrentUserView user = currentUsers.currentUser(query.userId());
        TicketFilter filter = new TicketFilter(query.priorities(), access.analystFor(user, query.analystId()),
                query.categoryId(), query.resolutionStatus());
        ZoneId zone = zoneOf(user);
        PerformancePeriod period = period(query, LocalDate.ofInstant(clock.instant(), zone));
        return meter.measure(filter, period, zone, configs.findByActiveTrue().orElse(null));
    }

    /** The days still to come are left out, so a running month is compared with as many earlier days. */
    private static PerformancePeriod period(PerformanceQuery query, LocalDate today) {
        LocalDate to = query.to() == null ? today : query.to();
        LocalDate from = query.from() == null ? to.withDayOfMonth(1) : query.from();
        if (from.isAfter(to)) {
            throw new DomainRuleViolationException("The start date must be on or before the end date.");
        }
        if (!to.isBefore(from.plusYears(MAX_YEARS))) {
            throw new DomainRuleViolationException("The period must not be longer than " + MAX_YEARS + " years.");
        }
        return new PerformancePeriod(from, to.isAfter(today) && !from.isAfter(today) ? today : to);
    }

    private static ZoneId zoneOf(CurrentUserView user) {
        try {
            return ZoneId.of(user.timeZone());
        } catch (DateTimeException invalidZone) {
            return ZoneOffset.UTC;
        }
    }
}
