package com.itsupport.commandcenter.sla.application.command;

import java.util.List;
import java.util.UUID;

/**
 * A new SLA policy version for a priority (and calendar), as configured by the owner. Every value
 * is the owner's: nothing is defaulted.
 *
 * @param priorityCode            P1 to P5
 * @param calendarId              business calendar; required for {@code BUSINESS}
 * @param timingMode              {@code CALENDAR} or {@code BUSINESS}
 * @param targetResponseSeconds   optional first-response target
 * @param targetResolutionSeconds resolution target
 * @param waitingPausesClock      whether WAITING stops the clock
 * @param warningPct              APPROACHING threshold, % of the target
 * @param criticalPct             CRITICAL threshold, % of the target
 * @param escalationThresholds    ascending % thresholds for in-app escalations
 */
public record PublishSlaPolicyCommand(String priorityCode, UUID calendarId, String timingMode,
        Long targetResponseSeconds, long targetResolutionSeconds, boolean waitingPausesClock, int warningPct,
        int criticalPct, List<Integer> escalationThresholds) {
}
