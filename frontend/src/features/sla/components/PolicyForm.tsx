import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm, useWatch, type Path } from 'react-hook-form';
import { PRIORITY_META } from '@/components/common';
import { Button } from '@/components/ui/button';
import { FormAlert, InputField, SelectField } from '@/features/tickets/components/fields';
import { tr } from '@/lib/i18n';
import { usePublishSlaPolicy } from '../api';
import { policyFormSchema, policyFormToRequest, type PolicyFormValues } from '../schemas';
import { mapSlaServerError } from '../serverErrors';
import type { SlaCalendar, SlaPolicy } from '../types';

const FIELDS: readonly (keyof PolicyFormValues)[] = [
  'priorityCode',
  'timingMode',
  'calendarId',
  'resolutionHours',
  'resolutionMinutes',
  'responseHours',
  'responseMinutes',
  'waitingPausesClock',
  'warningPct',
  'criticalPct',
  'escalationThresholds',
];

const SERVER_MAPPING = {
  aliases: {
    targetResolutionSeconds: 'resolutionHours',
    targetResponseSeconds: 'responseHours',
  },
  keywords: [
    ['escalation', 'escalationThresholds'],
    ['critical', 'criticalPct'],
    ['warning', 'warningPct'],
    ['calendar', 'calendarId'],
    ['response', 'responseHours'],
    ['resolution', 'resolutionHours'],
  ],
} as const;

export type PolicyFormProps = {
  defaultValues: PolicyFormValues;
  calendars: readonly SlaCalendar[];
  onPublished: (policy: SlaPolicy) => void;
  onCancel: () => void;
};

/**
 * Publishes a new policy version for one priority (owner only). Nothing is defaulted: the owner
 * types every target and threshold (SLA_ARCHITECTURE.md §2).
 */
export function PolicyForm({ defaultValues, calendars, onPublished, onCancel }: PolicyFormProps) {
  const publish = usePublishSlaPolicy();
  const [formError, setFormError] = useState<string | null>(null);
  const {
    register,
    handleSubmit,
    setError,
    control,
    formState: { errors, isSubmitting },
  } = useForm<PolicyFormValues>({ resolver: zodResolver(policyFormSchema), defaultValues });
  const timingMode = useWatch({ control, name: 'timingMode' });
  const priority = PRIORITY_META[defaultValues.priorityCode];

  const onSubmit = handleSubmit(async (values) => {
    setFormError(null);
    try {
      onPublished(await publish.mutateAsync(policyFormToRequest(values)));
    } catch (error) {
      const mapped = mapSlaServerError(error, FIELDS, SERVER_MAPPING);
      Object.entries(mapped.fieldErrors).forEach(([field, message]) =>
        setError(field as Path<PolicyFormValues>, { type: 'server', message }),
      );
      setFormError(mapped.formError);
    }
  });

  return (
    <form
      noValidate
      onSubmit={(event) => void onSubmit(event)}
      aria-label={`SLA policy for ${defaultValues.priorityCode} ${priority.label}`}
      className="flex flex-col gap-4 rounded-xl border bg-card p-4"
    >
      {formError !== null ? <FormAlert>{formError}</FormAlert> : null}
      <input type="hidden" {...register('priorityCode')} />

      <fieldset className="grid gap-4 md:grid-cols-2">
        <legend className="sr-only">{tr('Timing')}</legend>
        <SelectField
          label="Timing mode"
          required
          error={errors.timingMode?.message}
          {...register('timingMode')}
        >
          <option value="CALENDAR">{tr('Calendar time (every hour counts)')}</option>
          <option value="BUSINESS">{tr('Business hours (working time only)')}</option>
        </SelectField>
        {timingMode === 'BUSINESS' ? (
          <SelectField
            label="Business calendar"
            required
            error={errors.calendarId?.message}
            hint={calendars.length === 0 ? 'Create a business calendar first.' : undefined}
            {...register('calendarId')}
          >
            <option value="">{tr('Choose a calendar…')}</option>
            {calendars.map((calendar) => (
              <option key={calendar.id} value={calendar.id}>
                {calendar.name} ({calendar.zoneId})
              </option>
            ))}
          </SelectField>
        ) : null}
      </fieldset>

      <fieldset className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <legend className="mb-2 text-sm font-medium text-foreground">{tr('Targets')}</legend>
        <InputField
          label="Resolution target — hours"
          inputMode="numeric"
          required
          error={errors.resolutionHours?.message}
          {...register('resolutionHours')}
        />
        <InputField
          label="Resolution target — minutes"
          inputMode="numeric"
          error={errors.resolutionMinutes?.message}
          {...register('resolutionMinutes')}
        />
        <InputField
          label="Response target — hours"
          inputMode="numeric"
          hint="Optional"
          error={errors.responseHours?.message}
          {...register('responseHours')}
        />
        <InputField
          label="Response target — minutes"
          inputMode="numeric"
          hint="Optional"
          error={errors.responseMinutes?.message}
          {...register('responseMinutes')}
        />
      </fieldset>

      <fieldset className="grid gap-4 sm:grid-cols-3">
        <legend className="mb-2 text-sm font-medium text-foreground">{tr('Thresholds')}</legend>
        <InputField
          label="Approaching at (% consumed)"
          inputMode="numeric"
          required
          error={errors.warningPct?.message}
          {...register('warningPct')}
        />
        <InputField
          label="Critical at (% consumed)"
          inputMode="numeric"
          required
          error={errors.criticalPct?.message}
          {...register('criticalPct')}
        />
        <InputField
          label="Escalation thresholds (%)"
          hint="Optional, ascending, comma-separated (e.g. 80, 100, 150)"
          error={errors.escalationThresholds?.message}
          {...register('escalationThresholds')}
        />
      </fieldset>

      <label className="flex items-center gap-2 text-sm text-foreground">
        <input
          type="checkbox"
          className="size-4 rounded border-input focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
          {...register('waitingPausesClock')}
        />
        {tr('Time in Waiting pauses the SLA clock')}
      </label>

      <div className="flex flex-wrap justify-end gap-2">
        <Button variant="ghost" onClick={onCancel}>
          Cancel
        </Button>
        <Button type="submit" variant="primary" disabled={isSubmitting}>
          {isSubmitting ? 'Publishing…' : 'Publish new version'}
        </Button>
      </div>
    </form>
  );
}
