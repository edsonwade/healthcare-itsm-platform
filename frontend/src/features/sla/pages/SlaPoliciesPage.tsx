import { CalendarClock, Pencil, Plus, Trash2 } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router';
import {
  EmptyState,
  ErrorState,
  LoadingSkeleton,
  PageHeader,
  PriorityBadge,
  type PriorityCode,
} from '@/components/common';
import { Button } from '@/components/ui/button';
import { FormAlert } from '@/features/tickets/components/fields';
import { formatDuration } from '@/lib/time';
import { tr } from '@/lib/i18n';
import {
  useCanConfigureSla,
  usePriorities,
  useRetireSlaPolicy,
  useSlaCalendars,
  useSlaPolicies,
} from '../api';
import { PolicyForm } from '../components/PolicyForm';
import { emptyPolicyForm, policyToForm } from '../schemas';
import type { SlaCalendar, SlaPolicy } from '../types';

/**
 * SLA policies per priority (FRONTEND_ARCHITECTURE.md `sla`: SlaPoliciesPage, thresholds).
 * Every role reads; only the owner publishes a new version or retires one. A priority with no
 * active version shows "SLA not configured": no default targets are ever assumed.
 */
export function SlaPoliciesPage() {
  const canConfigure = useCanConfigureSla();
  const priorities = usePriorities();
  const policies = useSlaPolicies();
  const calendars = useSlaCalendars();
  const retire = useRetireSlaPolicy();
  const [editing, setEditing] = useState<PriorityCode | null>(null);
  const [retireError, setRetireError] = useState<string | null>(null);
  const [confirming, setConfirming] = useState<PriorityCode | null>(null);

  const header = (
    <PageHeader
      title="SLA policies"
      description="Resolution and response targets per priority. Publishing creates a new version; open cycles keep the version they started with."
      actions={
        <Link
          to="/settings/sla/calendars"
          className="inline-flex h-10 items-center gap-2 rounded-full px-4 text-sm font-medium text-foreground hover:bg-accent focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          <CalendarClock aria-hidden="true" className="size-4" />
          {tr('Business calendars')}
        </Link>
      }
    />
  );

  if (priorities.isPending || policies.isPending || calendars.isPending) {
    return (
      <div className="flex flex-col gap-6">
        {header}
        <LoadingSkeleton rows={5} label="Loading SLA policies…" />
      </div>
    );
  }
  if (priorities.isError || policies.isError || calendars.isError) {
    const error = priorities.error ?? policies.error ?? calendars.error;
    return (
      <div className="flex flex-col gap-6">
        {header}
        <ErrorState
          title="SLA policies could not be loaded"
          description={error?.message ?? 'Try again.'}
          onRetry={() => {
            void priorities.refetch();
            void policies.refetch();
            void calendars.refetch();
          }}
        />
      </div>
    );
  }

  const activeByPriority = new Map(
    policies.data.filter((p) => p.active).map((p) => [p.priorityId, p]),
  );
  const calendarNames = new Map(calendars.data.map((c: SlaCalendar) => [c.id, c.name]));

  const onRetire = async (policy: SlaPolicy) => {
    setRetireError(null);
    try {
      await retire.mutateAsync(policy.id);
      setConfirming(null);
    } catch (error) {
      setRetireError(error instanceof Error ? error.message : 'The policy could not be retired.');
    }
  };

  return (
    <div className="flex flex-col gap-6">
      {header}
      {retireError !== null ? <FormAlert>{retireError}</FormAlert> : null}
      {priorities.data.length === 0 ? (
        <EmptyState
          title="No priorities"
          description="The priorities P1–P5 are missing from the catalog."
        />
      ) : (
        <ul className="flex flex-col gap-3" aria-label="Policies by priority">
          {priorities.data.map((priority) => {
            const policy = activeByPriority.get(priority.id);
            const isEditing = editing === priority.code;
            return (
              <li
                key={priority.id}
                className="flex flex-col gap-3 rounded-xl border bg-card/60 p-4"
              >
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div className="flex flex-wrap items-center gap-3">
                    <PriorityBadge priority={priority.code} />
                    {policy === undefined ? (
                      <span className="text-sm text-sla-muted">{tr('SLA not configured')}</span>
                    ) : (
                      <PolicySummary
                        policy={policy}
                        calendarName={calendarNames.get(policy.calendarId ?? '')}
                      />
                    )}
                  </div>
                  {canConfigure && !isEditing ? (
                    <div className="flex gap-2">
                      <Button
                        size="sm"
                        variant={policy === undefined ? 'secondary' : 'ghost'}
                        onClick={() => setEditing(priority.code)}
                        aria-label={`${policy === undefined ? 'Configure' : 'Edit'} ${priority.code} policy`}
                      >
                        {policy === undefined ? (
                          <Plus aria-hidden="true" className="size-4" />
                        ) : (
                          <Pencil aria-hidden="true" className="size-4" />
                        )}
                        {policy === undefined ? 'Configure' : 'Edit'}
                      </Button>
                      {policy !== undefined ? (
                        <Button
                          size="sm"
                          variant="ghost"
                          onClick={() => setConfirming(priority.code)}
                          aria-label={`Retire ${priority.code} policy`}
                        >
                          <Trash2 aria-hidden="true" className="size-4" />
                          Retire
                        </Button>
                      ) : null}
                    </div>
                  ) : null}
                </div>
                {confirming === priority.code && policy !== undefined ? (
                  <div
                    role="alertdialog"
                    aria-label={`Retire the ${priority.code} policy`}
                    className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-destructive/40 px-3 py-2"
                  >
                    <p className="text-sm text-foreground">
                      Retire the {priority.code} policy? New cycles of {priority.code} will show
                      &ldquo;SLA not configured&rdquo;; open cycles keep their version.
                    </p>
                    <div className="flex gap-2">
                      <Button size="sm" variant="ghost" onClick={() => setConfirming(null)}>
                        Keep it
                      </Button>
                      <Button
                        size="sm"
                        variant="secondary"
                        disabled={retire.isPending}
                        onClick={() => void onRetire(policy)}
                      >
                        Retire policy
                      </Button>
                    </div>
                  </div>
                ) : null}
                {isEditing ? (
                  <PolicyForm
                    defaultValues={
                      policy === undefined
                        ? emptyPolicyForm(priority.code)
                        : policyToForm(priority.code, policy)
                    }
                    calendars={calendars.data}
                    onPublished={() => setEditing(null)}
                    onCancel={() => setEditing(null)}
                  />
                ) : null}
              </li>
            );
          })}
        </ul>
      )}
      {!canConfigure ? (
        <p className="text-sm text-muted-foreground">
          {tr('Only the owner can change SLA policies.')}
        </p>
      ) : null}
    </div>
  );
}

function PolicySummary({
  policy,
  calendarName,
}: {
  policy: SlaPolicy;
  calendarName: string | undefined;
}) {
  const items = [
    ['Resolution', formatDuration(policy.targetResolutionSeconds)],
    [
      'Response',
      policy.targetResponseSeconds === null ? '—' : formatDuration(policy.targetResponseSeconds),
    ],
    [
      'Timing',
      policy.timingMode === 'BUSINESS'
        ? `Business hours · ${calendarName ?? 'unknown calendar'}`
        : 'Calendar time',
    ],
    ['Thresholds', `approaching ${policy.warningPct}% · critical ${policy.criticalPct}%`],
    ['Waiting', policy.waitingPausesClock ? 'pauses the clock' : 'does not pause'],
  ] as const;
  return (
    <dl className="flex flex-wrap gap-x-4 gap-y-1 text-sm">
      {items.map(([term, value]) => (
        <div key={term} className="flex gap-1">
          <dt className="text-muted-foreground">{tr(term)}:</dt>
          <dd className="font-mono tabular-nums text-foreground">{value}</dd>
        </div>
      ))}
    </dl>
  );
}
