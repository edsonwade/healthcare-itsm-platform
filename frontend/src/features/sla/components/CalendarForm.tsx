import { zodResolver } from '@hookform/resolvers/zod';
import { Plus, Trash2 } from 'lucide-react';
import { useState } from 'react';
import { useFieldArray, useForm, type Path } from 'react-hook-form';
import { Button } from '@/components/ui/button';
import { FormAlert, InputField, SelectField } from '@/features/tickets/components/fields';
import { tr } from '@/lib/i18n';
import { useSaveSlaCalendar } from '../api';
import { calendarFormSchema, calendarFormToRequest, type CalendarFormValues } from '../schemas';
import { mapSlaServerError } from '../serverErrors';
import { DAYS_OF_WEEK, type SlaCalendar } from '../types';

const FIELDS = ['name', 'zoneId', 'defaultCalendar', 'workingHours', 'holidays'] as const;

const SERVER_MAPPING = {
  keywords: [
    ['name', 'name'],
    ['zone', 'zoneId'],
    ['overlap', 'workingHours'],
    ['window', 'workingHours'],
    ['holiday', 'holidays'],
  ],
} as const;

const DAY_LABEL: Record<(typeof DAYS_OF_WEEK)[number], string> = {
  MONDAY: 'Monday',
  TUESDAY: 'Tuesday',
  WEDNESDAY: 'Wednesday',
  THURSDAY: 'Thursday',
  FRIDAY: 'Friday',
  SATURDAY: 'Saturday',
  SUNDAY: 'Sunday',
};

export type CalendarFormProps = {
  /** null to create a calendar. */
  calendar: SlaCalendar | null;
  defaultValues: CalendarFormValues;
  onSaved: (calendar: SlaCalendar) => void;
  onCancel: () => void;
  /** 409 stale: the calendar changed since it was read; the page reloads it. */
  onStale: () => void;
};

/**
 * Creates or saves a business calendar (owner only): zone, weekly working windows (several per
 * day allowed, no overlaps; 24:00 ends the day) and holidays. Saving replaces the windows and
 * holidays (SLA_ARCHITECTURE.md §3).
 */
export function CalendarForm({
  calendar,
  defaultValues,
  onSaved,
  onCancel,
  onStale,
}: CalendarFormProps) {
  const save = useSaveSlaCalendar();
  const [formError, setFormError] = useState<string | null>(null);
  const {
    register,
    handleSubmit,
    setError,
    control,
    formState: { errors, isSubmitting },
  } = useForm<CalendarFormValues>({ resolver: zodResolver(calendarFormSchema), defaultValues });
  const windows = useFieldArray({ control, name: 'workingHours' });
  const holidays = useFieldArray({ control, name: 'holidays' });
  const title = calendar === null ? 'New business calendar' : `Edit ${calendar.name}`;

  const onSubmit = handleSubmit(async (values) => {
    setFormError(null);
    try {
      const saved = await save.mutateAsync({
        id: calendar?.id ?? null,
        request: calendarFormToRequest(values, calendar?.version ?? null),
      });
      onSaved(saved);
    } catch (error) {
      const mapped = mapSlaServerError(error, FIELDS, SERVER_MAPPING);
      Object.entries(mapped.fieldErrors).forEach(([field, message]) =>
        setError(field as Path<CalendarFormValues>, { type: 'server', message }),
      );
      if (mapped.stale && calendar !== null) {
        setFormError(`${mapped.formError} Reload the calendar before saving again.`);
        onStale();
      } else {
        setFormError(mapped.formError);
      }
    }
  });

  return (
    <form
      noValidate
      aria-label={title}
      onSubmit={(event) => void onSubmit(event)}
      className="flex flex-col gap-5 rounded-xl border bg-card p-4"
    >
      <h2 className="font-display text-xl font-light text-foreground">{tr(title)}</h2>
      {formError !== null ? <FormAlert>{formError}</FormAlert> : null}

      <div className="grid gap-4 md:grid-cols-2">
        <InputField label="Name" required error={errors.name?.message} {...register('name')} />
        <InputField
          label="Time zone"
          required
          placeholder="Europe/Lisbon"
          hint="IANA zone; working hours and holidays are read in it."
          error={errors.zoneId?.message}
          {...register('zoneId')}
        />
      </div>
      <label className="flex items-center gap-2 text-sm text-foreground">
        <input
          type="checkbox"
          className="size-4 rounded border-input focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
          {...register('defaultCalendar')}
        />
        {tr('Default calendar (replaces the current default)')}
      </label>

      <fieldset className="flex flex-col gap-3">
        <legend className="mb-1 text-sm font-medium text-foreground">{tr('Working hours')}</legend>
        {errors.workingHours?.message !== undefined ? (
          <p className="text-xs font-medium text-destructive">{errors.workingHours.message}</p>
        ) : null}
        {windows.fields.length === 0 ? (
          <p className="text-sm text-muted-foreground">
            {tr('No working windows: a BUSINESS clock never counts.')}
          </p>
        ) : null}
        {windows.fields.map((field, index) => (
          <div key={field.id} className="grid items-start gap-3 sm:grid-cols-[1fr_8rem_8rem_auto]">
            <SelectField
              label={`Window ${index + 1} day`}
              error={errors.workingHours?.[index]?.day?.message}
              {...register(`workingHours.${index}.day`)}
            >
              {DAYS_OF_WEEK.map((day) => (
                <option key={day} value={day}>
                  {tr(DAY_LABEL[day])}
                </option>
              ))}
            </SelectField>
            <InputField
              label={`Window ${index + 1} start`}
              placeholder="09:00"
              className="font-mono"
              error={errors.workingHours?.[index]?.start?.message}
              {...register(`workingHours.${index}.start`)}
            />
            <InputField
              label={`Window ${index + 1} end`}
              placeholder="18:00"
              className="font-mono"
              error={errors.workingHours?.[index]?.end?.message}
              {...register(`workingHours.${index}.end`)}
            />
            <Button
              variant="ghost"
              size="sm"
              className="sm:mt-8"
              aria-label={`Remove window ${index + 1}`}
              onClick={() => windows.remove(index)}
            >
              <Trash2 aria-hidden="true" className="size-4" />
            </Button>
          </div>
        ))}
        <div>
          <Button size="sm" onClick={() => windows.append({ day: 'MONDAY', start: '', end: '' })}>
            <Plus aria-hidden="true" className="size-4" />
            Add working window
          </Button>
        </div>
      </fieldset>

      <fieldset className="flex flex-col gap-3">
        <legend className="mb-1 text-sm font-medium text-foreground">{tr('Holidays')}</legend>
        {errors.holidays?.message !== undefined ? (
          <p className="text-xs font-medium text-destructive">{errors.holidays.message}</p>
        ) : null}
        {holidays.fields.map((field, index) => (
          <div key={field.id} className="grid items-start gap-3 sm:grid-cols-[10rem_1fr_auto_auto]">
            <InputField
              type="date"
              label={`Holiday ${index + 1} date`}
              error={errors.holidays?.[index]?.date?.message}
              {...register(`holidays.${index}.date`)}
            />
            <InputField
              label={`Holiday ${index + 1} description`}
              error={errors.holidays?.[index]?.description?.message}
              {...register(`holidays.${index}.description`)}
            />
            <label className="flex items-center gap-2 text-sm text-foreground sm:mt-9">
              <input
                type="checkbox"
                className="size-4 rounded border-input focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                {...register(`holidays.${index}.recurringYearly`)}
              />
              {tr('Every year')}
            </label>
            <Button
              variant="ghost"
              size="sm"
              className="sm:mt-8"
              aria-label={`Remove holiday ${index + 1}`}
              onClick={() => holidays.remove(index)}
            >
              <Trash2 aria-hidden="true" className="size-4" />
            </Button>
          </div>
        ))}
        <div>
          <Button
            size="sm"
            onClick={() => holidays.append({ date: '', description: '', recurringYearly: false })}
          >
            <Plus aria-hidden="true" className="size-4" />
            Add holiday
          </Button>
        </div>
      </fieldset>

      <div className="flex flex-wrap justify-end gap-2">
        <Button variant="ghost" onClick={onCancel}>
          Cancel
        </Button>
        <Button type="submit" variant="primary" disabled={isSubmitting}>
          {isSubmitting ? 'Saving…' : calendar === null ? 'Create calendar' : 'Save calendar'}
        </Button>
      </div>
    </form>
  );
}
