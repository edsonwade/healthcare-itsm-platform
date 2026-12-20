package com.itsupport.commandcenter.sla.application;

import com.itsupport.commandcenter.catalog.application.CatalogQueryService;
import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.DomainRuleViolationException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.sla.application.command.PublishSlaPolicyCommand;
import com.itsupport.commandcenter.sla.domain.BusinessCalendarRepository;
import com.itsupport.commandcenter.sla.domain.SlaPolicy;
import com.itsupport.commandcenter.sla.domain.SlaPolicyRepository;
import com.itsupport.commandcenter.sla.domain.SlaPolicyTerms;
import com.itsupport.commandcenter.sla.domain.SlaTimingMode;
import java.time.Clock;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * SLA policy configuration (owner only, SECURITY_ARCHITECTURE.md §5). A policy is never edited:
 * publishing creates a new version effective now and retires the active version of the same
 * priority and calendar, so cycles already running keep the terms they started with
 * (SLA_ARCHITECTURE.md §2). Only the owner's values are stored; nothing is defaulted.
 */
@Service
@Transactional
@PreAuthorize("hasRole('OWNER')")
public class SlaPolicyCommandService {

    private final SlaPolicyRepository policies;
    private final BusinessCalendarRepository calendars;
    private final CatalogQueryService catalog;
    private final UuidGenerator ids;
    private final Clock clock;

    public SlaPolicyCommandService(SlaPolicyRepository policies, BusinessCalendarRepository calendars,
            CatalogQueryService catalog, UuidGenerator ids, Clock clock) {
        this.policies = policies;
        this.calendars = calendars;
        this.catalog = catalog;
        this.ids = ids;
        this.clock = clock;
    }

    /** Publishes a new version for the command's priority and calendar. */
    public SlaPolicyView publish(PublishSlaPolicyCommand command) {
        Objects.requireNonNull(command, "command");
        UUID priorityId = catalog.priority(command.priorityCode()).id();
        SlaPolicyTerms terms = terms(priorityId, command);
        if (terms.calendarId() != null && !calendars.existsById(terms.calendarId())) {
            throw NotFoundException.of("Business calendar", terms.calendarId());
        }
        // Retire the active version first: the partial unique index allows one active per (priority, calendar).
        policies.findByPriorityIdAndActiveTrue(priorityId).stream()
                .filter(active -> Objects.equals(active.getCalendarId(), terms.calendarId()))
                .forEach(SlaPolicy::deactivate);
        policies.flush();
        SlaPolicy created = SlaPolicy.create(ids.next(), terms, clock.instant());
        try {
            policies.saveAndFlush(created);
        } catch (DataIntegrityViolationException concurrent) {
            throw new ConflictException("Another version of this SLA policy was published at the same time. "
                    + "Reload and try again.");
        }
        return SlaPolicyView.of(created);
    }

    /** Retires a version without replacement: new cycles of its priority become NOT_CONFIGURED. */
    public SlaPolicyView deactivate(UUID policyId) {
        SlaPolicy policy = policies.findById(policyId).orElseThrow(() -> NotFoundException.of("SLA policy", policyId));
        policy.deactivate();
        policies.flush();
        return SlaPolicyView.of(policy);
    }

    private static SlaPolicyTerms terms(UUID priorityId, PublishSlaPolicyCommand command) {
        try {
            SlaTimingMode mode = SlaTimingMode.valueOf(
                    Objects.requireNonNull(command.timingMode(), "timingMode").strip().toUpperCase(Locale.ROOT));
            return new SlaPolicyTerms(priorityId, command.calendarId(), mode, command.targetResponseSeconds(),
                    command.targetResolutionSeconds(), command.waitingPausesClock(), command.warningPct(),
                    command.criticalPct(), command.escalationThresholds());
        } catch (IllegalArgumentException | NullPointerException invalid) {
            throw new DomainRuleViolationException("Invalid SLA policy: " + invalid.getMessage());
        }
    }
}
