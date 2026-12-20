package com.itsupport.commandcenter.sla.api.dto;

import com.itsupport.commandcenter.sla.application.command.PublishSlaPolicyCommand;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * A new SLA policy version. Every target and threshold is required from the owner: nothing is
 * defaulted (SLA_ARCHITECTURE.md §2). Cross-field rules (warning below critical, ascending
 * escalations, calendar for BUSINESS) are checked by the domain and answered with 422.
 */
public record PublishSlaPolicyRequest(
        @NotBlank @Pattern(regexp = "P[1-5]", message = "must be one of P1, P2, P3, P4, P5") String priorityCode,
        UUID calendarId,
        @NotBlank @Pattern(regexp = "CALENDAR|BUSINESS", message = "must be CALENDAR or BUSINESS") String timingMode,
        @Positive Long targetResponseSeconds,
        @NotNull @Positive Long targetResolutionSeconds,
        @NotNull Boolean waitingPausesClock,
        @NotNull @Min(1) @Max(99) Integer warningPct,
        @NotNull @Min(2) @Max(100) Integer criticalPct,
        @Size(max = 20) List<@NotNull @Min(1) @Max(999) Integer> escalationThresholds) {

    public PublishSlaPolicyCommand toCommand() {
        return new PublishSlaPolicyCommand(priorityCode, calendarId, timingMode, targetResponseSeconds,
                targetResolutionSeconds, waitingPausesClock, warningPct, criticalPct,
                escalationThresholds == null ? List.of() : escalationThresholds);
    }
}
