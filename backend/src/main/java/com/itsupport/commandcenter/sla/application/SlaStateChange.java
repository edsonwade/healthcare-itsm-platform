package com.itsupport.commandcenter.sla.application;

/**
 * Result of re-evaluating a cycle: the state before and the SLA after. The scheduler publishes an
 * event only when {@link #changed()} (TASK-027).
 */
public record SlaStateChange(String previousState, SlaTrackingView current) {

    public boolean changed() {
        return !previousState.equals(current.state());
    }
}
