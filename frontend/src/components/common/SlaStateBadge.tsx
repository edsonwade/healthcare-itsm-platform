import { Pause } from 'lucide-react';
import { useT } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { BADGE_BASE, SLA_STATE_META, type SlaState } from './statusMeta';

export type SlaStateBadgeProps = {
  state: SlaState;
  /** Clock frozen while the ticket is WAITING with the pause rule (SLA_ARCHITECTURE.md). */
  paused?: boolean;
  /** Pre-formatted overdue time (e.g. "2d 03h 15m"), shown only for BREACHED. */
  overdue?: string;
  /** Link to the SLA settings, shown only for NOT_CONFIGURED. */
  settingsHref?: string;
  /**
   * Announce state changes to screen readers (`aria-live="polite"`). Only the state label is
   * live: the overdue time stays outside the region so ticking values are never announced.
   */
  announce?: boolean;
  className?: string;
};

/** SLA state as label + icon + color; breached shows overdue time, paused shows a pause icon. */
export function SlaStateBadge({
  state,
  paused = false,
  overdue,
  settingsHref,
  announce = false,
  className,
}: SlaStateBadgeProps) {
  const t = useT();
  const meta = SLA_STATE_META[state];
  const Icon = meta.icon;
  const showSettingsLink = state === 'NOT_CONFIGURED' && settingsHref !== undefined;

  return (
    <span className={cn(BADGE_BASE, meta.className, className)} data-sla-state={state}>
      <Icon aria-hidden="true" className="size-3.5 shrink-0" />
      <span {...(announce ? { 'aria-live': 'polite' as const } : {})}>
        {showSettingsLink ? (
          <a
            href={settingsHref}
            className="underline underline-offset-2 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
          >
            {t(meta.label)}
          </a>
        ) : (
          t(meta.label)
        )}
        {paused ? ` (${t('paused')})` : null}
      </span>
      {paused ? <Pause aria-hidden="true" className="size-3.5 shrink-0" /> : null}
      {state === 'BREACHED' && overdue !== undefined ? (
        <>
          {/* Real space so assistive technology reads two words (the flex gap is visual only). */}{' '}
          <span className="font-mono tabular-nums">
            · {overdue} {t('overdue')}
          </span>
        </>
      ) : null}
    </span>
  );
}
