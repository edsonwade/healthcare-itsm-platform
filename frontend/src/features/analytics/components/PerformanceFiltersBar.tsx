import { X } from 'lucide-react';
import { useId, type ReactNode } from 'react';
import { PRIORITY_META, type PriorityCode } from '@/components/common';
import { Button } from '@/components/ui/button';
import { categoryNames } from '@/features/tickets/api';
import { PRIORITY_CODES } from '@/features/tickets/schemas';
import type { Category } from '@/features/tickets/types';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { DEFAULT_FILTERS, hasActiveFilters, isRangeValid } from '../schemas';
import type { PerformanceFilters, PeriodLength, ResolutionStatus } from '../types';

export type PerformanceFiltersBarProps = {
  filters: PerformanceFilters;
  categories: readonly Category[] | undefined;
  /** Every change goes to the URL. */
  onChange: (next: PerformanceFilters) => void;
};

const inputClass =
  'h-9 rounded-md border border-input bg-background px-2 text-sm tabular-nums text-foreground ' +
  'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring';

function Field({ id, label, children }: { id: string; label: string; children: ReactNode }) {
  return (
    <div className="flex flex-col gap-1">
      <label htmlFor={id} className="text-xs font-medium text-muted-foreground">
        {tr(label)}
      </label>
      {children}
    </div>
  );
}

/** Date, category, resolution status and priority filters (Doc §3.11), and the period length. */
export function PerformanceFiltersBar({
  filters,
  categories,
  onChange,
}: PerformanceFiltersBarProps) {
  const id = useId();
  const valid = isRangeValid(filters);
  const change = (patch: Partial<PerformanceFilters>) => onChange({ ...filters, ...patch });

  const togglePriority = (code: PriorityCode, checked: boolean) =>
    change({
      priorities: PRIORITY_CODES.filter((item) =>
        item === code ? checked : filters.priorities.includes(item),
      ),
    });

  return (
    <section aria-label="Filters" className="glass-panel flex flex-col gap-3 p-4">
      <div className="flex flex-wrap items-end gap-4">
        <Field id={`${id}-from`} label="From">
          <input
            id={`${id}-from`}
            type="date"
            className={inputClass}
            value={filters.from ?? ''}
            onChange={(event) => change({ from: event.target.value || null })}
          />
        </Field>
        <Field id={`${id}-to`} label="To">
          <input
            id={`${id}-to`}
            type="date"
            className={cn(inputClass, !valid && 'border-destructive')}
            value={filters.to ?? ''}
            aria-invalid={!valid}
            aria-describedby={valid ? undefined : `${id}-range-error`}
            onChange={(event) => change({ to: event.target.value || null })}
          />
        </Field>
        <Field id={`${id}-category`} label="Category">
          <select
            id={`${id}-category`}
            className={inputClass}
            value={filters.categoryId ?? ''}
            onChange={(event) => change({ categoryId: event.target.value || null })}
          >
            <option value="">{tr('All categories')}</option>
            {[...categoryNames(categories)].map(([categoryId, name]) => (
              <option key={categoryId} value={categoryId}>
                {name}
              </option>
            ))}
          </select>
        </Field>
        <Field id={`${id}-status`} label="Resolution status">
          <select
            id={`${id}-status`}
            className={inputClass}
            value={filters.resolutionStatus ?? ''}
            onChange={(event) =>
              change({ resolutionStatus: (event.target.value || null) as ResolutionStatus | null })
            }
          >
            <option value="">{tr('All tickets')}</option>
            <option value="RESOLVED">{tr('Resolved now')}</option>
            <option value="UNRESOLVED">{tr('Not resolved now')}</option>
          </select>
        </Field>
        <Field id={`${id}-period`} label="Group by">
          <select
            id={`${id}-period`}
            className={inputClass}
            value={filters.period}
            onChange={(event) => change({ period: event.target.value as PeriodLength })}
          >
            <option value="MONTH">{tr('Month')}</option>
            <option value="WEEK">{tr('Week')}</option>
          </select>
        </Field>
      </div>

      <div className="flex flex-wrap items-end gap-4">
        <fieldset className="flex flex-col gap-1">
          <legend className="mb-1 text-xs font-medium text-muted-foreground">
            {tr('Priority')}
          </legend>
          <div className="flex flex-wrap gap-2">
            {PRIORITY_CODES.map((code) => {
              const meta = PRIORITY_META[code];
              const Icon = meta.icon;
              const checked = filters.priorities.includes(code);
              return (
                <label
                  key={code}
                  className={cn(
                    'inline-flex cursor-pointer items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium',
                    'has-[:focus-visible]:ring-2 has-[:focus-visible]:ring-ring',
                    checked ? meta.className : 'border-border text-muted-foreground',
                  )}
                >
                  <input
                    type="checkbox"
                    className="sr-only"
                    checked={checked}
                    onChange={(event) => togglePriority(code, event.target.checked)}
                  />
                  <Icon aria-hidden="true" className="size-3.5" />
                  <span>
                    <span className="font-mono">{code}</span> {tr(meta.label)}
                  </span>
                </label>
              );
            })}
          </div>
        </fieldset>
        {hasActiveFilters(filters) ? (
          <Button
            variant="ghost"
            size="sm"
            onClick={() => onChange({ ...DEFAULT_FILTERS, period: filters.period })}
          >
            <X aria-hidden="true" className="size-4" />
            Clear filters
          </Button>
        ) : null}
      </div>

      {valid ? null : (
        <p id={`${id}-range-error`} role="alert" className="text-sm text-destructive">
          {tr('The start date must be on or before the end date.')}
        </p>
      )}
    </section>
  );
}
