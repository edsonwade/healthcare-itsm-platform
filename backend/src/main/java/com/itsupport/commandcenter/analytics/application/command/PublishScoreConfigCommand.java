package com.itsupport.commandcenter.analytics.application.command;

import java.math.BigDecimal;

/** New score weights (must add up to 1) and the weight of each priority in the SLA component. */
public record PublishScoreConfigCommand(BigDecimal slaWeight, BigDecimal resolutionWeight, BigDecimal qualityWeight,
        BigDecimal effectivenessWeight, BigDecimal workloadWeight, int p1Weight, int p2Weight, int p3Weight,
        int p4Weight, int p5Weight) {
}
