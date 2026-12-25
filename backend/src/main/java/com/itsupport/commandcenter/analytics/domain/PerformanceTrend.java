package com.itsupport.commandcenter.analytics.domain;

import java.math.BigDecimal;
import java.util.List;

/**
 * Where a series of values is heading: the direction of the straight line that fits it best (least
 * squares), so one good week does not hide a decline. It is the direction of the values; for a figure
 * where lower is better, such as resolution time, falling is an improvement.
 */
public enum PerformanceTrend {
    RISING,
    FALLING,
    STABLE,
    /** Fewer than two values. */
    UNKNOWN;

    /** @param values oldest first, one for each period; {@code null} for a period without a value */
    public static PerformanceTrend of(List<BigDecimal> values) {
        long count = 0;
        long places = 0;
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal placed = BigDecimal.ZERO;
        for (int place = 0; place < values.size(); place++) {
            BigDecimal value = values.get(place);
            if (value != null) {
                count++;
                places += place;
                total = total.add(value);
                placed = placed.add(value.multiply(BigDecimal.valueOf(place)));
            }
        }
        if (count < 2) {
            return UNKNOWN;
        }
        // Sign of the slope; its denominator is always positive.
        int direction = placed.multiply(BigDecimal.valueOf(count))
                .compareTo(total.multiply(BigDecimal.valueOf(places)));
        return direction > 0 ? RISING : direction < 0 ? FALLING : STABLE;
    }
}
