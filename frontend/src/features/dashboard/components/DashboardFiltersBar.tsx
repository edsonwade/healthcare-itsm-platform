import { X } from 'lucide-react';
import { useId } from 'react';
import { PRIORITY_META, type PriorityCode } from '@/components/common';
import { Button } from '@/components/ui/button';
import { tr } from '@/lib/i18n';
import { cn } from '@/lib/utils';
import { hasActiveFilters, isRangeValid, PRIORITY_CODES } from '../schemas';
import type { DashboardFilters } from '../types';

export type DashboardFiltersBarProps = {
  filters: DashboardFilters;
  onChange: (next: DashboardFilters) => void;
};

const inputClass =
  'h-9 rounded-md border border-input bg-background px-2 text-sm tabular-nums text-foreground ' +
  'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring';

/** Date and priority filters (Doc §3.1). Every change goes to the URL through `onChange`. */
export function DashboardFiltersBar({ filters, onChange }: DashboardFiltersBarProps) {
  const id = useId();
  const rangeError = isRangeValid(filters)
    ? null
    : 'The start date must be on or before the end date.';

  const togglePriority = (code: PriorityCode, checked: boolean) => {
    const wanted = new Set(filters.priorities);
    if (checked) wanted.add(code);
    else wanted.delete(code);
    onChange({ ...filters, priorities: PRIORITY_CODES.filter((c) => wanted.has(c)) });
  };

  return (
    <section aria-label="Filters" className="glass-panel flex flex-col gap-3 p-4">
      <div className="flex flex-wrap items-end gap-4">
        <div className="flex flex-col gap-1">
          <label htmlFor={`${id}-from`} className="text-xs font-medium text-muted-foreground">
            {tr('From')}
          </label>
          <input
            id={`${id}-from`}
            type="date"
            className={inputClass}
            value={filters.from ?? ''}
            onChange={(event) => onChange({ ...filters, from: event.target.value || null })}
          />
        </div>
        <div className="flex flex-col gap-1">
          <label htmlFor={`${id}-to`} className="text-xs font-medium text-muted-foreground">
            {tr('To')}
          </label>
          <input
            id={`${id}-to`}
            type="date"
            className={cn(inputClass, rangeError !== null && 'border-destructive')}
            value={filters.to ?? ''}
            aria-invalid={rangeError !== null}
            aria-describedby={rangeError !== null ? `${id}-range-error` : undefined}
            onChange={(event) => onChange({ ...filters, to: event.target.value || null })}
          />
        </div>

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
            onClick={() => onChange({ from: null, to: null, priorities: [] })}
          >
            <X aria-hidden="true" className="size-4" />
            Clear filters
          </Button>
        ) : null}
      </div>
      {rangeError !== null ? (
        <p id={`${id}-range-error`} role="alert" className="text-sm text-destructive">
          {tr(rangeError)}
        </p>
      ) : null}
    </section>
  );
}
