package com.itsupport.commandcenter.resolution.domain;

import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import java.util.Objects;

/**
 * What a resolution measured for its cycle: the calendar seconds from cycle start to resolution,
 * the seconds the SLA clock consumed ({@code null} when no SLA policy applied) and the SLA outcome.
 */
public record ResolutionMeasure(long calendarSeconds, Long slaSeconds, SlaOutcome outcome) {

    public ResolutionMeasure {
        Objects.requireNonNull(outcome, "outcome");
        if (calendarSeconds < 0 || (slaSeconds != null && slaSeconds < 0)) {
            throw new DomainRuleViolationException("Resolution durations cannot be negative.");
        }
    }
}
