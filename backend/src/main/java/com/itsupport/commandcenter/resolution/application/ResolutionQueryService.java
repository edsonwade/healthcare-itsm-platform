package com.itsupport.commandcenter.resolution.application;

import com.itsupport.commandcenter.resolution.application.ResolutionViews.CycleView;
import com.itsupport.commandcenter.resolution.application.ResolutionViews.ResolutionView;
import com.itsupport.commandcenter.resolution.domain.Resolution;
import com.itsupport.commandcenter.resolution.domain.ResolutionCycleRepository;
import com.itsupport.commandcenter.resolution.domain.ResolutionRepository;
import com.itsupport.commandcenter.shared.error.NotFoundException;
import com.itsupport.commandcenter.ticket.application.TicketQueryService;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Resolution cycles and resolutions of a ticket. Every signed-in role reads. */
@Service
@Transactional(readOnly = true)
public class ResolutionQueryService {

    private final ResolutionCycleRepository cycles;
    private final ResolutionRepository resolutions;
    private final TicketQueryService tickets;
    private final Clock clock;

    public ResolutionQueryService(ResolutionCycleRepository cycles, ResolutionRepository resolutions,
            TicketQueryService tickets, Clock clock) {
        this.cycles = cycles;
        this.resolutions = resolutions;
        this.tickets = tickets;
        this.clock = clock;
    }

    /**
     * The ticket's cycles, oldest first, each with its resolution rows (corrections included).
     *
     * @throws NotFoundException (404) for an unknown ticket
     */
    public List<CycleView> cycles(UUID ticketId) {
        UUID id = tickets.ticket(ticketId).id();
        Instant now = clock.instant();
        List<Resolution> rows = resolutions.findAllByTicketIdOrderByCreatedAtAscIdAsc(id);
        Map<UUID, UUID> supersededBy = supersededBy(rows);
        Map<UUID, List<ResolutionView>> byCycle = rows.stream().collect(Collectors.groupingBy(
                Resolution::getCycleId,
                Collectors.mapping(row -> ResolutionViews.resolution(row, supersededBy.get(row.getId())),
                        Collectors.toList())));
        return cycles.findAllByTicketIdOrderByCycleNumberAsc(id).stream()
                .map(cycle -> ResolutionViews.cycle(cycle, byCycle.getOrDefault(cycle.getId(), List.of()), now))
                .toList();
    }

    /** @throws NotFoundException (404) for an unknown resolution */
    public ResolutionView resolution(UUID resolutionId) {
        Resolution row = resolutions.findById(resolutionId)
                .orElseThrow(() -> NotFoundException.of("Resolution", resolutionId));
        UUID newer = resolutions.findBySupersedesId(row.getId()).map(Resolution::getId).orElse(null);
        return ResolutionViews.resolution(row, newer);
    }

    private static Map<UUID, UUID> supersededBy(List<Resolution> rows) {
        Map<UUID, UUID> map = new HashMap<>();
        rows.stream().filter(Resolution::isCorrection).forEach(row -> map.put(row.getSupersedesId(), row.getId()));
        return map;
    }
}
