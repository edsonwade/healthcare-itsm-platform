package com.itsupport.commandcenter.resolution.application;

import com.itsupport.commandcenter.resolution.application.ResolutionViews.ResolutionView;
import com.itsupport.commandcenter.resolution.application.command.CorrectResolutionCommand;
import com.itsupport.commandcenter.resolution.domain.Resolution;
import com.itsupport.commandcenter.resolution.domain.ResolutionRepository;
import com.itsupport.commandcenter.resolution.domain.ResolutionText;
import com.itsupport.commandcenter.shared.error.ConflictException;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.shared.id.UuidGenerator;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import java.time.Clock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Corrections of resolutions. A resolution is never changed: a correction records a new row whose
 * {@code supersedes_id} points to the corrected one, which stays as it was. Only the row in force can
 * be corrected, once; the database index {@code uk_resolutions_supersedes} refuses a second
 * correction of the same row when two requests race. OWNER and ANALYST write.
 */
@Service
@Transactional
@PreAuthorize("hasAnyRole('OWNER', 'ANALYST')")
public class ResolutionCommandService {

    private static final String ARCHIVED = "ARCHIVED";

    private final ResolutionRepository resolutions;
    private final TicketQueryService tickets;
    private final UuidGenerator ids;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public ResolutionCommandService(ResolutionRepository resolutions, TicketQueryService tickets, UuidGenerator ids,
            Clock clock, ApplicationEventPublisher events) {
        this.resolutions = resolutions;
        this.tickets = tickets;
        this.ids = ids;
        this.clock = clock;
        this.events = events;
    }

    /**
     * Records a correction of a resolution.
     *
     * @throws NotFoundException (404) for an unknown resolution
     * @throws ConflictException (409) when the resolution was already corrected (correct the newest
     *         row instead) or the ticket is archived
     */
    public ResolutionView correct(CorrectResolutionCommand command) {
        Resolution original = resolutions.findById(command.resolutionId())
                .orElseThrow(() -> NotFoundException.of("Resolution", command.resolutionId()));
        if (ARCHIVED.equals(tickets.ticket(original.getTicketId()).status())) {
            throw new ConflictException("The ticket is archived; unarchive it to correct its resolution.");
        }
        resolutions.findBySupersedesId(original.getId()).ifPresent(newer -> {
            throw new ConflictException("This resolution was already corrected by " + newer.getId()
                    + "; correct the newest one.");
        });
        Resolution correction;
        try {
            correction = resolutions.saveAndFlush(original.correctedBy(ids.next(),
                    new ResolutionText(command.summary(), command.rootCause(), command.solution())));
        } catch (DataIntegrityViolationException raced) {
            throw new ConflictException("This resolution was corrected at the same time; reload it.");
        }
        events.publishEvent(new ResolutionCorrected(correction.getTicketId(), correction.getCycleId(),
                correction.getId(), original.getId(), clock.instant()));
        return ResolutionViews.resolution(correction, null);
    }
}
