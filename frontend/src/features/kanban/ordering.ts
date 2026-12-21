import type { SlaState } from '@/components/common';
import type { TicketSla } from '@/features/sla/types';
import type { TicketSummary } from '@/features/tickets/types';
import type { KanbanSort } from './types';

/** What ordering needs from a ticket's SLA; absent while it loads or if it failed. */
export type SlaSortKey = {
  state: SlaState;
  remainingSeconds: number | null;
  deadlineAt: string | null;
};

export function slaSortKey(sla: TicketSla | undefined): SlaSortKey | undefined {
  const current = sla?.current;
  if (current === undefined || current === null) return undefined;
  return {
    state: current.state,
    remainingSeconds: current.remainingSeconds,
    deadlineAt: current.deadlineAt,
  };
}

/** Most severe first; tickets without an SLA come after every open SLA state. */
const SEVERITY: Record<SlaState, number> = {
  BREACHED: 0,
  CRITICAL: 1,
  APPROACHING: 2,
  WITHIN_SLA: 3,
  NOT_CONFIGURED: 4,
  RESOLVED_OUTSIDE_SLA: 5,
  RESOLVED_WITHIN_SLA: 6,
};

const compareText = (a: string, b: string): number => (a < b ? -1 : a > b ? 1 : 0);

/** Ascending with missing values last. */
function compareNumber(a: number | null | undefined, b: number | null | undefined): number {
  if (a === b || ((a ?? null) === null && (b ?? null) === null)) return 0;
  if (a === null || a === undefined) return 1;
  if (b === null || b === undefined) return -1;
  return a - b;
}

const epoch = (iso: string | null | undefined): number | null =>
  iso === null || iso === undefined ? null : Date.parse(iso);

/**
 * Orders the cards of a column. Urgency is SLA severity, then remaining time, then priority
 * (enterprise-ui-ux skill); every order ends in received time and id, so it is total and stable.
 */
export function sortTickets(
  tickets: readonly TicketSummary[],
  slaByTicket: ReadonlyMap<string, SlaSortKey>,
  sort: KanbanSort,
): TicketSummary[] {
  const tieBreak = (a: TicketSummary, b: TicketSummary): number =>
    compareNumber(epoch(a.receivedAt), epoch(b.receivedAt)) || compareText(a.id, b.id);
  const byPriority = (a: TicketSummary, b: TicketSummary): number =>
    compareText(a.priorityCode, b.priorityCode);

  return [...tickets].sort((a, b) => {
    const slaA = slaByTicket.get(a.id);
    const slaB = slaByTicket.get(b.id);
    if (sort === 'received') return tieBreak(a, b);
    if (sort === 'deadline') {
      return (
        compareNumber(epoch(slaA?.deadlineAt), epoch(slaB?.deadlineAt)) ||
        byPriority(a, b) ||
        tieBreak(a, b)
      );
    }
    return (
      SEVERITY[slaA?.state ?? 'NOT_CONFIGURED'] - SEVERITY[slaB?.state ?? 'NOT_CONFIGURED'] ||
      compareNumber(slaA?.remainingSeconds, slaB?.remainingSeconds) ||
      byPriority(a, b) ||
      tieBreak(a, b)
    );
  });
}
