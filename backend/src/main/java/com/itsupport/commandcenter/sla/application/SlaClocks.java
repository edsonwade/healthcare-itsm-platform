package com.itsupport.commandcenter.sla.application;

import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.sla.domain.BusinessCalendar;
import com.itsupport.commandcenter.sla.domain.BusinessCalendarRepository;
import com.itsupport.commandcenter.sla.domain.SlaDeadlineCalculator;
import com.itsupport.commandcenter.sla.domain.SlaPolicy;
import com.itsupport.commandcenter.sla.domain.SlaPolicyRepository;
import com.itsupport.commandcenter.sla.domain.SlaPolicyTerms;
import com.itsupport.commandcenter.sla.domain.SlaTimingMode;
import com.itsupport.commandcenter.sla.domain.SlaTracking;
import org.springframework.stereotype.Component;

/**
 * Loads what the engine needs to evaluate a cycle: the terms of the policy version the cycle
 * started with and the clock of that policy (its business calendar in BUSINESS mode). A cycle
 * without a policy counts in plain calendar time.
 */
@Component
class SlaClocks {

    private final SlaPolicyRepository policies;
    private final BusinessCalendarRepository calendars;

    SlaClocks(SlaPolicyRepository policies, BusinessCalendarRepository calendars) {
        this.policies = policies;
        this.calendars = calendars;
    }

    Context of(SlaTracking tracking) {
        if (tracking.getPolicyId() == null) {
            return new Context(null, SlaDeadlineCalculator.calendarTime(), null);
        }
        SlaPolicy policy = policies.findById(tracking.getPolicyId())
                .orElseThrow(() -> NotFoundException.of("SLA policy", tracking.getPolicyId()));
        SlaPolicyTerms terms = policy.terms();
        return new Context(terms, clockOf(terms), terms.timingMode().name());
    }

    SlaDeadlineCalculator clockOf(SlaPolicyTerms terms) {
        if (terms.timingMode() != SlaTimingMode.BUSINESS) {
            return SlaDeadlineCalculator.forPolicy(terms, null);
        }
        BusinessCalendar calendar = calendars.findById(terms.calendarId())
                .orElseThrow(() -> NotFoundException.of("Business calendar", terms.calendarId()));
        return SlaDeadlineCalculator.forPolicy(terms, calendar.toSlaCalendar());
    }

    /**
     * @param terms      {@code null} for a cycle without a policy
     * @param timingMode {@code CALENDAR} or {@code BUSINESS}; {@code null} for a cycle without a policy
     */
    record Context(SlaPolicyTerms terms, SlaDeadlineCalculator clock, String timingMode) {
    }
}
