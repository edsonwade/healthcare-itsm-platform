import {
  AlarmClock,
  Archive,
  ArrowDown,
  ChevronsDown,
  CircleAlert,
  CircleCheck,
  CircleCheckBig,
  CircleDot,
  CircleSlash,
  CircleX,
  Clock,
  Hourglass,
  ListTodo,
  LoaderCircle,
  OctagonAlert,
  RotateCcw,
  TimerOff,
  TriangleAlert,
  type LucideIcon,
} from 'lucide-react';

/*
 * Visual language for priority, ticket status and SLA state (enterprise-ui-ux skill).
 * Every entry has a text label and an icon, so color is never the only indicator.
 * Class names are written out in full so Tailwind can find them.
 */

export type PriorityCode = 'P1' | 'P2' | 'P3' | 'P4' | 'P5';

/** Ticket lifecycle states (APPLICATION_ARCHITECTURE.md). */
export type TicketStatus =
  'NEW' | 'TO_DO' | 'IN_PROGRESS' | 'WAITING' | 'RESOLVED' | 'REOPENED' | 'ARCHIVED';

/** SLA states produced by the backend SlaStateEvaluator (SLA_ARCHITECTURE.md). */
export type SlaState =
  | 'WITHIN_SLA'
  | 'APPROACHING'
  | 'CRITICAL'
  | 'BREACHED'
  | 'RESOLVED_WITHIN_SLA'
  | 'RESOLVED_OUTSIDE_SLA'
  | 'NOT_CONFIGURED';

export type VisualMeta = {
  label: string;
  icon: LucideIcon;
  className: string;
};

export const PRIORITY_META: Record<PriorityCode, VisualMeta> = {
  P1: {
    label: 'Critical',
    icon: OctagonAlert,
    className: 'border-priority-p1/50 bg-priority-p1/10 text-priority-p1',
  },
  P2: {
    label: 'High',
    icon: TriangleAlert,
    className: 'border-priority-p2/50 bg-priority-p2/10 text-priority-p2',
  },
  P3: {
    label: 'Medium',
    icon: CircleAlert,
    className: 'border-priority-p3/50 bg-priority-p3/10 text-priority-p3',
  },
  P4: {
    label: 'Low',
    icon: ArrowDown,
    className: 'border-priority-p4/50 bg-priority-p4/10 text-priority-p4',
  },
  P5: {
    label: 'Very low',
    icon: ChevronsDown,
    className: 'border-priority-p5/50 bg-priority-p5/10 text-priority-p5',
  },
};

/** Status badges are neutral: the label and icon carry the meaning, not a hue. */
const neutral = 'border-border bg-muted text-foreground';

export const TICKET_STATUS_META: Record<TicketStatus, VisualMeta> = {
  NEW: { label: 'New', icon: CircleDot, className: neutral },
  TO_DO: { label: 'To do', icon: ListTodo, className: neutral },
  IN_PROGRESS: { label: 'In progress', icon: LoaderCircle, className: neutral },
  WAITING: { label: 'Waiting', icon: Hourglass, className: neutral },
  RESOLVED: { label: 'Resolved', icon: CircleCheck, className: neutral },
  REOPENED: { label: 'Reopened', icon: RotateCcw, className: neutral },
  ARCHIVED: {
    label: 'Archived',
    icon: Archive,
    className: 'border-border bg-muted text-muted-foreground',
  },
};

export const SLA_STATE_META: Record<SlaState, VisualMeta> = {
  WITHIN_SLA: {
    label: 'Within SLA',
    icon: CircleCheck,
    className: 'border-sla-within/50 bg-sla-within/10 text-sla-within',
  },
  APPROACHING: {
    label: 'Approaching',
    icon: Clock,
    className: 'border-sla-approaching/50 bg-sla-approaching/10 text-sla-approaching',
  },
  CRITICAL: {
    label: 'Critical',
    icon: AlarmClock,
    // The only state allowed to pulse (skill); disabled under prefers-reduced-motion.
    className:
      'border-sla-critical bg-sla-critical/10 text-sla-critical motion-safe:animate-sla-pulse',
  },
  BREACHED: {
    label: 'Breached',
    icon: TimerOff,
    className: 'border-sla-breached bg-sla-breached/10 text-sla-breached font-semibold',
  },
  RESOLVED_WITHIN_SLA: {
    label: 'Resolved within SLA',
    icon: CircleCheckBig,
    className: 'border-sla-within bg-transparent text-sla-within',
  },
  RESOLVED_OUTSIDE_SLA: {
    label: 'Resolved outside SLA',
    icon: CircleX,
    className: 'border-sla-breached bg-transparent text-sla-breached',
  },
  NOT_CONFIGURED: {
    label: 'SLA not configured',
    icon: CircleSlash,
    className: 'border-dashed border-border bg-transparent text-sla-muted',
  },
};

/**
 * Shared badge shape. Tinted badges use `/10` backgrounds: the contrast of every status token
 * on that tint is checked by src/styles/__tests__/tokens.test.ts (BADGE_TINT = 0.1).
 */
export const BADGE_BASE =
  'inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-medium';
