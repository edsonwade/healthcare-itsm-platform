import { ErrorState, LoadingSkeleton, SlaCountdown, SlaStateBadge } from '@/components/common';
import { useTicketSla } from '../api';

export const SLA_SETTINGS_HREF = '/settings/sla/policies';

export type TicketSlaCountdownProps = {
  ticketId: string;
  /** The user's profile zone, for the "resumes at" time. */
  timeZone?: string;
  className?: string;
};

/**
 * The live countdown of a ticket's current SLA cycle (`GET /tickets/{id}/sla`): ticks locally and
 * refetches at the next working-time transition, on focus and every 5 minutes.
 */
export function TicketSlaCountdown({ ticketId, timeZone, className }: TicketSlaCountdownProps) {
  const sla = useTicketSla(ticketId);

  if (sla.isPending) return <LoadingSkeleton rows={1} label="Loading SLA…" className={className} />;
  if (sla.isError) {
    return (
      <ErrorState
        title="SLA could not be loaded"
        description={sla.error.message}
        onRetry={() => void sla.refetch()}
        className={className}
      />
    );
  }
  const current = sla.data.current;
  if (current === null) {
    return (
      <SlaStateBadge
        state="NOT_CONFIGURED"
        settingsHref={SLA_SETTINGS_HREF}
        {...(className !== undefined ? { className } : {})}
      />
    );
  }
  return (
    <SlaCountdown
      state={current.state}
      remainingSeconds={current.remainingSeconds}
      paused={current.paused}
      clockRunning={sla.data.clockRunning}
      timingMode={current.timingMode}
      serverTime={sla.data.serverTime}
      nextWorkingTransitionAt={sla.data.nextWorkingTransitionAt}
      receivedAt={sla.dataUpdatedAt}
      onTransition={() => void sla.refetch()}
      settingsHref={SLA_SETTINGS_HREF}
      {...(timeZone !== undefined ? { timeZone } : {})}
      {...(className !== undefined ? { className } : {})}
    />
  );
}
