package com.itsupport.commandcenter.analytics.api.dto;

import com.itsupport.commandcenter.analytics.application.command.PublishScoreConfigCommand;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;

/**
 * New score weights. Every value is required from the owner: nothing is defaulted. That the five
 * component weights add up to 1 is checked by the domain and answered with 422.
 */
public record PublishScoreWeightsRequest(
        @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 4) BigDecimal slaWeight,
        @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 4) BigDecimal resolutionWeight,
        @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 4) BigDecimal qualityWeight,
        @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 4) BigDecimal effectivenessWeight,
        @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 4) BigDecimal workloadWeight,
        @NotNull @PositiveOrZero @Max(1000) Integer p1Weight,
        @NotNull @PositiveOrZero @Max(1000) Integer p2Weight,
        @NotNull @PositiveOrZero @Max(1000) Integer p3Weight,
        @NotNull @PositiveOrZero @Max(1000) Integer p4Weight,
        @NotNull @PositiveOrZero @Max(1000) Integer p5Weight) {

    public PublishScoreConfigCommand toCommand() {
        return new PublishScoreConfigCommand(slaWeight, resolutionWeight, qualityWeight, effectivenessWeight,
                workloadWeight, p1Weight, p2Weight, p3Weight, p4Weight, p5Weight);
    }
}
