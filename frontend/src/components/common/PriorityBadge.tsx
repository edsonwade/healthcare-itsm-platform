import { useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { BADGE_BASE, PRIORITY_META, type PriorityCode } from './statusMeta';

export type PriorityBadgeProps = {
  priority: PriorityCode;
  className?: string;
};

/** Priority shown as code + label + icon + color, e.g. "P1 Critical" (never color alone). */
export function PriorityBadge({ priority, className }: PriorityBadgeProps) {
  const meta = PRIORITY_META[priority];
  const Icon = meta.icon;
  const t = useT();
  return (
    <span className={cn(BADGE_BASE, meta.className, className)} data-priority={priority}>
      <Icon aria-hidden="true" className="size-3.5 shrink-0" />
      <span>
        <span className="font-mono">{priority}</span> {t(meta.label)}
      </span>
    </span>
  );
}
