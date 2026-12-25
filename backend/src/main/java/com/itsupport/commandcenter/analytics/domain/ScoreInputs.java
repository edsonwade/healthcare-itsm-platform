package com.itsupport.commandcenter.analytics.domain;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * The figures of one period the score is made of. Root causes and their difficulty are not among
 * them, so a hard case does not lower the score by itself (Doc §3.12).
 *
 * @param slaByPriority         cycles that met or breached their SLA in the period, by priority code
 * @param consumptionRatios     consumed time / SLA target of each cycle resolved in the period
 * @param activeTickets         tickets resolved or reopened in the period
 * @param reopenedTickets       those of them that were reopened in the period
 * @param resolutions           cycles resolved in the period
 * @param firstTimeResolutions  those that were a ticket's first and were not reopened by the period's end
 * @param baselineResolutions   resolutions an earlier period usually had, {@code null} when unknown
 */
public record ScoreInputs(Map<String, SlaTally> slaByPriority, List<BigDecimal> consumptionRatios, long activeTickets,
        long reopenedTickets, long resolutions, long firstTimeResolutions, BigDecimal baselineResolutions) {

    public ScoreInputs {
        slaByPriority = Map.copyOf(slaByPriority);
        consumptionRatios = List.copyOf(consumptionRatios);
    }

    /** Cycles of one priority; each cycle counts once, in the period it met or breached its SLA. */
    public record SlaTally(long met, long breached) {
    }

    boolean hasActivity() {
        return activeTickets > 0 || slaByPriority.values().stream().anyMatch(tally -> tally.breached() > 0);
    }
}
