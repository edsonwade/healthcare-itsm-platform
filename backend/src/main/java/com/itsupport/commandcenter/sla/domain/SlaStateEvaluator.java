package com.itsupport.commandcenter.sla.domain;

/**
 * SLA state of a cycle as a pure function of the policy, the consumed time and the cycle's status
 * (SLA_ARCHITECTURE.md §5):
 *
 * <table>
 *   <caption>State rules, first match wins</caption>
 *   <tr><td>no active policy</td><td>NOT_CONFIGURED</td></tr>
 *   <tr><td>resolved, consumed &le; target</td><td>RESOLVED_WITHIN_SLA</td></tr>
 *   <tr><td>resolved, consumed &gt; target</td><td>RESOLVED_OUTSIDE_SLA</td></tr>
 *   <tr><td>paused</td><td>previous state, frozen</td></tr>
 *   <tr><td>consumed &gt; target</td><td>BREACHED</td></tr>
 *   <tr><td>consumed &ge; critical % of target</td><td>CRITICAL</td></tr>
 *   <tr><td>consumed &ge; warning % of target</td><td>APPROACHING</td></tr>
 *   <tr><td>otherwise</td><td>WITHIN_SLA</td></tr>
 * </table>
 *
 * Consumed equal to the target is still within the SLA: a cycle is breached only past it.
 */
public final class SlaStateEvaluator {

    private SlaStateEvaluator() {
    }

    /**
     * @param terms           the policy version of the cycle; {@code null} when none is configured
     * @param consumedSeconds counted seconds consumed so far (or until resolution)
     * @param resolved        the cycle is resolved
     * @param paused          the clock is stopped by the waiting rule
     * @param previous        the state stored before this evaluation; {@code null} for a new cycle
     */
    public static SlaEvaluation evaluate(SlaPolicyTerms terms, long consumedSeconds, boolean resolved, boolean paused,
            SlaState previous) {
        long consumed = Math.max(0, consumedSeconds);
        if (terms == null) {
            return new SlaEvaluation(SlaState.NOT_CONFIGURED, consumed, null, null, null, false);
        }
        long target = terms.targetResolutionSeconds();
        long remaining = target - consumed;
        int pct = (int) Math.min(Integer.MAX_VALUE, Math.multiplyExact(consumed, 100L) / target);
        boolean stopped = paused && !resolved;
        return new SlaEvaluation(state(terms, consumed, resolved, stopped, previous), consumed, target, remaining, pct,
                stopped);
    }

    private static SlaState state(SlaPolicyTerms terms, long consumed, boolean resolved, boolean paused,
            SlaState previous) {
        long target = terms.targetResolutionSeconds();
        if (resolved) {
            return consumed <= target ? SlaState.RESOLVED_WITHIN_SLA : SlaState.RESOLVED_OUTSIDE_SLA;
        }
        if (paused && previous != null && previous != SlaState.NOT_CONFIGURED && !previous.isResolved()) {
            return previous;
        }
        if (consumed > target) {
            return SlaState.BREACHED;
        }
        long scaled = Math.multiplyExact(consumed, 100L);
        if (scaled >= Math.multiplyExact((long) terms.criticalPct(), target)) {
            return SlaState.CRITICAL;
        }
        if (scaled >= Math.multiplyExact((long) terms.warningPct(), target)) {
            return SlaState.APPROACHING;
        }
        return SlaState.WITHIN_SLA;
    }
}
