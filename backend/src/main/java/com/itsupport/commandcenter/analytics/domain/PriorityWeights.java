package com.itsupport.commandcenter.analytics.domain;

/** How much a cycle of each priority counts in the SLA component. At least one weight is positive. */
public record PriorityWeights(int p1, int p2, int p3, int p4, int p5) {

    public PriorityWeights {
        if (p1 < 0 || p2 < 0 || p3 < 0 || p4 < 0 || p5 < 0) {
            throw new IllegalArgumentException("Priority weights must not be negative.");
        }
        if (p1 == 0 && p2 == 0 && p3 == 0 && p4 == 0 && p5 == 0) {
            throw new IllegalArgumentException("At least one priority weight must be above 0.");
        }
    }

    public int of(String priorityCode) {
        return switch (priorityCode) {
            case "P1" -> p1;
            case "P2" -> p2;
            case "P3" -> p3;
            case "P4" -> p4;
            case "P5" -> p5;
            default -> throw new IllegalArgumentException("Unknown priority " + priorityCode);
        };
    }
}
