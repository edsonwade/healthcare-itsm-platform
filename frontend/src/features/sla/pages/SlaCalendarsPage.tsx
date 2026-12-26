import { CalendarDays, ListChecks, Pencil, Plus, Star } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router';
import { EmptyState, ErrorState, LoadingSkeleton, PageHeader } from '@/components/common';
import { Button } from '@/components/ui/button';
import { tr } from '@/lib/i18n';
import { useCanConfigureSla, useSlaCalendars } from '../api';
import { CalendarForm } from '../components/CalendarForm';
import { calendarToForm, emptyCalendarForm } from '../schemas';
import { DAYS_OF_WEEK, type SlaCalendar } from '../types';

const SHORT_DAY: Record<(typeof DAYS_OF_WEEK)[number], string> = {
  MONDAY: 'Mon',
  TUESDAY: 'Tue',
  WEDNESDAY: 'Wed',
  THURSDAY: 'Thu',
  FRIDAY: 'Fri',
  SATURDAY: 'Sat',
  SUNDAY: 'Sun',
};

type Editing = { kind: 'new' } | { kind: 'edit'; id: string } | null;

/**
 * Business calendars (FRONTEND_ARCHITECTURE.md `sla`: CalendarPage — working hours, working days,
 * holidays). No calendar is predefined; BUSINESS policies need one. Every role reads; only the
 * owner creates or saves.
 */
export function SlaCalendarsPage() {
  const canConfigure = useCanConfigureSla();
  const calendars = useSlaCalendars();
  const [editing, setEditing] = useState<Editing>(null);

  const header = (
    <PageHeader
      title="Business calendars"
      description="Working hours and holidays used by SLA policies in business-hours mode."
      actions={
        <>
          <Link
            to="/settings/sla/policies"
            className="inline-flex h-10 items-center gap-2 rounded-full px-4 text-sm font-medium text-foreground hover:bg-accent focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
          >
            <ListChecks aria-hidden="true" className="size-4" />
            {tr('SLA policies')}
          </Link>
          {canConfigure && editing === null ? (
            <Button variant="primary" onClick={() => setEditing({ kind: 'new' })}>
              <Plus aria-hidden="true" className="size-4" />
              New calendar
            </Button>
          ) : null}
        </>
      }
    />
  );

  if (calendars.isPending) {
    return (
      <div className="flex flex-col gap-6">
        {header}
        <LoadingSkeleton rows={4} label="Loading business calendars…" />
      </div>
    );
  }
  if (calendars.isError) {
    return (
      <div className="flex flex-col gap-6">
        {header}
        <ErrorState
          title="Business calendars could not be loaded"
          description={calendars.error.message}
          onRetry={() => void calendars.refetch()}
        />
      </div>
    );
  }

  const close = () => setEditing(null);

  return (
    <div className="flex flex-col gap-6">
      {header}
      {editing?.kind === 'new' ? (
        <CalendarForm
          calendar={null}
          defaultValues={emptyCalendarForm()}
          onSaved={close}
          onCancel={close}
          onStale={() => void calendars.refetch()}
        />
      ) : null}
      {calendars.data.length === 0 && editing === null ? (
        <EmptyState
          icon={CalendarDays}
          title="No business calendars"
          description={
            canConfigure
              ? 'Create one to use business-hours SLA policies.'
              : 'The owner has not created a business calendar yet.'
          }
          {...(canConfigure
            ? {
                action: (
                  <Button variant="secondary" onClick={() => setEditing({ kind: 'new' })}>
                    <Plus aria-hidden="true" className="size-4" />
                    Create a calendar
                  </Button>
                ),
              }
            : {})}
        />
      ) : null}
      <ul className="flex flex-col gap-3" aria-label="Business calendars">
        {calendars.data.map((calendar) =>
          editing?.kind === 'edit' && editing.id === calendar.id ? (
            <li key={calendar.id}>
              <CalendarForm
                calendar={calendar}
                defaultValues={calendarToForm(calendar)}
                onSaved={close}
                onCancel={close}
                onStale={() => void calendars.refetch()}
              />
            </li>
          ) : (
            <li key={calendar.id} className="flex flex-col gap-2 rounded-xl border bg-card/60 p-4">
              <CalendarSummary calendar={calendar} />
              {canConfigure && editing === null ? (
                <div>
                  <Button
                    size="sm"
                    variant="ghost"
                    aria-label={`Edit ${calendar.name}`}
                    onClick={() => setEditing({ kind: 'edit', id: calendar.id })}
                  >
                    <Pencil aria-hidden="true" className="size-4" />
                    Edit
                  </Button>
                </div>
              ) : null}
            </li>
          ),
        )}
      </ul>
      {!canConfigure ? (
        <p className="text-sm text-muted-foreground">
          {tr('Only the owner can change business calendars.')}
        </p>
      ) : null}
    </div>
  );
}

function CalendarSummary({ calendar }: { calendar: SlaCalendar }) {
  const byDay = DAYS_OF_WEEK.map((day) => ({
    day,
    windows: calendar.workingHours.filter((w) => w.day === day),
  })).filter((entry) => entry.windows.length > 0);
  return (
    <div className="flex flex-col gap-2">
      <h2 className="flex flex-wrap items-center gap-2 text-base font-medium text-foreground">
        {calendar.name}
        <span className="font-mono text-xs text-muted-foreground">{calendar.zoneId}</span>
        {calendar.defaultCalendar ? (
          <span className="inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-xs text-foreground">
            <Star aria-hidden="true" className="size-3" />
            {tr('Default')}
          </span>
        ) : null}
      </h2>
      {byDay.length === 0 ? (
        <p className="text-sm text-muted-foreground">{tr('No working hours.')}</p>
      ) : (
        <dl className="flex flex-wrap gap-x-4 gap-y-1 text-sm">
          {byDay.map(({ day, windows }) => (
            <div key={day} className="flex gap-1">
              <dt className="text-muted-foreground">{SHORT_DAY[day]}</dt>
              <dd className="font-mono tabular-nums text-foreground">
                {windows.map((w) => `${w.start.slice(0, 5)}–${w.end.slice(0, 5)}`).join(', ')}
              </dd>
            </div>
          ))}
        </dl>
      )}
      <p className="text-sm text-muted-foreground">
        {calendar.holidays.length === 0
          ? 'No holidays'
          : `${calendar.holidays.length} holiday${calendar.holidays.length === 1 ? '' : 's'}`}
      </p>
    </div>
  );
}
