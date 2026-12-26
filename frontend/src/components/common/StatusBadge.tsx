import { useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { BADGE_BASE, TICKET_STATUS_META, type TicketStatus } from './statusMeta';

export type StatusBadgeProps = {
  status: TicketStatus;
  className?: string;
};

/** Ticket lifecycle status: neutral pill with label + icon. */
export function StatusBadge({ status, className }: StatusBadgeProps) {
  const meta = TICKET_STATUS_META[status];
  const Icon = meta.icon;
  const t = useT();
  return (
    <span className={cn(BADGE_BASE, meta.className, className)} data-status={status}>
      <Icon aria-hidden="true" className="size-3.5 shrink-0" />
      <span>{t(meta.label)}</span>
    </span>
  );
}
